package lu.fgfc.jobs.domain

import lu.fgfc.jobs.R
import lu.fgfc.jobs.i18n.L10n

import androidx.room.withTransaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import lu.fgfc.jobs.data.MapJson
import lu.fgfc.jobs.data.db.AppDatabase
import lu.fgfc.jobs.data.db.JobDetailEntity
import lu.fgfc.jobs.data.db.JobEntity
import lu.fgfc.jobs.data.db.ScanEntity
import lu.fgfc.jobs.data.db.SnapshotEntryEntity
import lu.fgfc.jobs.data.parser.ExternalDetailParser
import lu.fgfc.jobs.data.parser.FgfcListParser
import lu.fgfc.jobs.data.parser.FgfcSelectors
import lu.fgfc.jobs.data.parser.LinkKind
import lu.fgfc.jobs.data.parser.ParsedJob
import lu.fgfc.jobs.data.parser.ParsedJobDetail
import lu.fgfc.jobs.data.parser.UrlNormalizer
import lu.fgfc.jobs.data.remote.PageFetchException
import lu.fgfc.jobs.data.remote.PageFetcher
import lu.fgfc.jobs.data.repo.SettingsRepository

/**
 * Runs one complete scan: load the FGFC job board (following a pagination should FGFC ever add
 * one), verify plausibility, diff against the last *fully successful* snapshot, then load the
 * employer pages of the offers that actually changed.
 *
 * The central invariant: a failed or incomplete scan writes **nothing**. The previous snapshot and
 * the whole local dataset stay exactly as they were.
 */
class ScanEngine(
    private val db: AppDatabase,
    private val fetcher: PageFetcher,
    private val settings: SettingsRepository,
    private val listParser: FgfcListParser = FgfcListParser(),
    private val detailParser: ExternalDetailParser = ExternalDetailParser(),
    private val now: () -> Long = System::currentTimeMillis
) {

    private class AbortScan(val reason: String, val incomplete: Boolean = false) : Exception(reason)

    suspend fun runScan(trigger: ScanTrigger, onProgress: (ScanProgress) -> Unit): ScanSummary {
        val jobDao = db.jobDao()
        val scanDao = db.scanDao()
        val logDao = db.logDao()

        val startedAt = now()
        val scanId = scanDao.insert(
            ScanEntity(startedAt = startedAt, finishedAt = null, status = ScanStatus.RUNNING.name, trigger = trigger.name)
        )
        val log = ScanLogger(logDao, scanId, now)

        var pagesLoaded = 0
        var jobsParsed = 0

        try {
            log.info("Scan #$scanId gestartet (Auslöser: ${trigger.name}). Quelle: ${FgfcSelectors.START_URL}")

            // ---------------------------------------------------------- 1. crawl
            val collected = LinkedHashMap<String, ParsedJob>()
            val visited = HashSet<String>()
            var nextUrl: String? = FgfcSelectors.START_URL
            val politeDelay = settings.current.politeDelayMs.toLong().coerceIn(200L, 5_000L)

            while (nextUrl != null) {
                val canonical = UrlNormalizer.canonicalize(nextUrl) ?: nextUrl
                if (!visited.add(canonical)) {
                    log.warn("Pagination-Schleife erkannt bei $nextUrl – Crawling beendet.")
                    break
                }
                if (pagesLoaded >= MAX_PAGES) {
                    throw AbortScan(L10n.get(R.string.scan_error_too_many_pages, MAX_PAGES), incomplete = true)
                }

                onProgress(
                    ScanProgress(
                        phase = ScanPhase.LOADING_BOARD,
                        startedAt = startedAt,
                        fraction = ScanProgress.loadingFraction(pagesLoaded),
                        pagesLoaded = pagesLoaded,
                        jobsFound = collected.size
                    )
                )

                val page = try {
                    fetcher.fetch(nextUrl) { attempt, backoff, reason ->
                        log.warn("Seite ${pagesLoaded + 1}: Versuch $attempt fehlgeschlagen ($reason). Neuer Versuch in $backoff ms.")
                    }
                } catch (e: PageFetchException) {
                    log.error("Seite ${pagesLoaded + 1} konnte nach ${e.attempts} Versuch(en) nicht geladen werden: ${e.message}", e)
                    throw AbortScan(describeFetchError(e))
                }

                pagesLoaded++
                val result = listParser.parse(page.document)
                log.info("Seite $pagesLoaded: HTTP ${page.httpStatus} – ${result.jobs.size} Stellen – ${page.finalUrl}")
                result.warnings.forEach { log.warn("Seite $pagesLoaded: $it") }

                if (result.structureProblem != null) {
                    log.error("Möglicher Parser-/Website-Strukturfehler: ${result.structureProblem}")
                    throw AbortScan(
                        L10n.get(R.string.scan_error_structure, result.structureProblem) + " " +
                            L10n.get(R.string.scan_data_unchanged)
                    )
                }

                result.jobs.forEach { job ->
                    val previous = collected.put(job.identityKey, job)
                    if (previous != null) {
                        log.warn("Doppelte Stelle über mehrere Seiten: ${job.title} (${job.identityKey}) – erster Treffer behalten.")
                        collected[job.identityKey] = previous
                    }
                }
                result.jobs.forEach { log.debug("Gelesen: ${it.title} · ${it.employer ?: "?"} · Frist ${it.applicationDeadline ?: "-"} · ${it.linkUrl ?: "kein Link"}") }

                nextUrl = result.nextPageUrl
                if (nextUrl != null) {
                    log.info("Weitere Seite gefunden: $nextUrl")
                    delay(politeDelay)
                }
            }

            jobsParsed = collected.size
            log.info("Crawling abgeschlossen: $pagesLoaded Seite(n), $jobsParsed eindeutige Stellen.")

            // ------------------------------------------- 2. previous snapshot
            val lastSuccessful = scanDao.lastSuccessful()
            val previousEntries = lastSuccessful?.let { scanDao.snapshotOf(it.scanId) } ?: emptyList()
            val previousHashes = previousEntries.associate { it.identityKey to it.contentHash }
            val isBaseline = lastSuccessful == null

            if (collected.isEmpty() && previousHashes.isNotEmpty()) {
                throw AbortScan(
                    L10n.get(R.string.scan_error_nothing_read, previousHashes.size) + " " +
                        L10n.get(R.string.scan_data_unchanged)
                )
            }

            // ------------------------------------------ 3. plausibility check
            // FGFC prints no total, so the scan is compared with the previous successful snapshot.
            if (SnapshotDiff.isSuspiciousDrop(previousHashes.size, jobsParsed)) {
                throw AbortScan(
                    L10n.get(R.string.scan_error_implausible, previousHashes.size, jobsParsed),
                    incomplete = true
                )
            }
            if (!isBaseline) log.info("Plausibilitätsprüfung bestanden (zuletzt ${previousHashes.size}, jetzt $jobsParsed).")

            // ------------------------------------------------------ 4. diff
            onProgress(
                ScanProgress(
                    phase = ScanPhase.COMPARING,
                    startedAt = startedAt,
                    fraction = ScanProgress.COMPARING_FRACTION,
                    pagesLoaded = pagesLoaded,
                    jobsFound = jobsParsed
                )
            )

            val existingJobs = jobDao.allJobs().associateBy { it.identityKey }
            val diff = SnapshotDiff.compute(
                current = collected.mapValues { it.value.contentHash },
                previous = previousHashes,
                knownKeys = existingJobs.keys,
                isBaseline = isBaseline,
                markAllNewOnBaseline = settings.current.markAllNewOnFirstImport
            )
            val states = diff.states
            val removedKeys = diff.removed

            log.info(
                "Vergleich: neu ${diff.newCount}, geändert ${diff.changedCount}, wieder erschienen ${diff.reappearedCount}, " +
                    "verschwunden ${removedKeys.size}, unverändert ${diff.unchangedCount}" +
                    if (isBaseline) " (Erstimport)" else ""
            )
            states.filterValues { it == ChangeState.NEW }.keys.forEach { log.info("Neu: ${collected[it]?.title} (${collected[it]?.employer})") }
            states.filterValues { it == ChangeState.CHANGED }.keys.forEach { log.info("Geändert: ${collected[it]?.title} (${collected[it]?.employer})") }
            removedKeys.forEach { key -> log.info("Verschwunden: ${existingJobs[key]?.title ?: key}") }

            // ------------------------------------------- 5. employer pages
            val detailCandidates = states
                .filterValues { it == ChangeState.NEW || it == ChangeState.REAPPEARED || it == ChangeState.CHANGED }
                .keys
                .toList()
            val fetchDetails = when {
                !settings.current.loadEmployerPages -> {
                    if (detailCandidates.isNotEmpty()) log.info("Arbeitgeberseiten laden ist in den Einstellungen deaktiviert.")
                    emptyList()
                }
                isBaseline && !settings.current.fetchDetailsOnBaseline -> {
                    log.info("Erstimport: Arbeitgeberseiten werden übersprungen (in den Einstellungen aktivierbar).")
                    emptyList()
                }
                else -> detailCandidates
            }

            val details = ArrayList<Pair<String, ParsedJobDetail>>(fetchDetails.size)
            val detailKinds = HashMap<String, LinkKind>()
            val detailsStartedAt = now()
            fetchDetails.forEachIndexed { index, key ->
                val job = collected[key] ?: return@forEachIndexed
                val url = job.linkUrl ?: return@forEachIndexed
                val kind = UrlNormalizer.kindOf(url)
                detailKinds[key] = kind
                onProgress(
                    ScanProgress(
                        phase = ScanPhase.DETAILS,
                        startedAt = startedAt,
                        fraction = ScanProgress.detailsFraction(index, fetchDetails.size),
                        pagesLoaded = pagesLoaded,
                        jobsFound = jobsParsed,
                        detailsDone = index,
                        detailsTotal = fetchDetails.size,
                        currentTitle = job.title,
                        phaseStartedAt = detailsStartedAt
                    )
                )
                if (kind == LinkKind.PDF) {
                    details += key to ParsedJobDetail(note = L10n.get(R.string.detail_note_pdf))
                    log.debug("PDF-Ausschreibung, kein Text-Abruf: $url")
                    return@forEachIndexed
                }
                try {
                    val page = fetcher.fetch(url) { attempt, backoff, reason ->
                        log.warn("Arbeitgeberseite $url: Versuch $attempt fehlgeschlagen ($reason), erneut in $backoff ms.")
                    }
                    val parsed = detailParser.parse(page.document)
                    parsed.warnings.forEach { log.warn("Arbeitgeberseite \"${job.title}\": $it") }
                    details += key to parsed
                    log.debug("Arbeitgeberseite geladen: HTTP ${page.httpStatus} – ${page.finalUrl} – ${parsed.description?.length ?: 0} Zeichen")
                } catch (e: PageFetchException) {
                    // Additional information only: its failure must not fail the scan.
                    if (e.kind == PageFetchException.Kind.NOT_HTML) {
                        details += key to ParsedJobDetail(note = L10n.get(R.string.detail_note_not_html, e.message.orEmpty()))
                    }
                    log.warn("Arbeitgeberseite konnte nicht gelesen werden ($url): ${e.message}")
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    log.warn("Arbeitgeberseite konnte nicht gelesen werden ($url): ${e.javaClass.simpleName}: ${e.message}")
                }
                if (index < fetchDetails.size - 1) delay(politeDelay)
            }

            // ------------------------------------------------------ 6. commit
            onProgress(
                ScanProgress(
                    phase = ScanPhase.SAVING,
                    startedAt = startedAt,
                    fraction = ScanProgress.SAVING_FRACTION,
                    pagesLoaded = pagesLoaded,
                    jobsFound = jobsParsed,
                    detailsDone = details.size,
                    detailsTotal = fetchDetails.size
                )
            )

            val timestamp = now()
            val detailByKey = details.toMap()
            val jobRows = collected.map { (key, job) ->
                toEntity(job, states.getValue(key), existingJobs[key], scanId, timestamp, detailByKey.containsKey(key))
            }
            val detailRows = details.map { (key, parsed) ->
                val job = collected.getValue(key)
                toDetailEntity(key, job.linkUrl.orEmpty(), detailKinds[key] ?: UrlNormalizer.kindOf(job.linkUrl), parsed, timestamp)
            }
            val snapshotRows = collected.map { (key, job) ->
                SnapshotEntryEntity(scanId = scanId, identityKey = key, contentHash = job.contentHash)
            }

            log.flush()
            val summary = ScanSummary(
                scanId = scanId,
                status = ScanStatus.SUCCESS,
                trigger = trigger,
                startedAt = startedAt,
                finishedAt = now(),
                pagesLoaded = pagesLoaded,
                jobsParsed = jobsParsed,
                totalReported = null,
                newCount = diff.newCount,
                changedCount = diff.changedCount,
                reappearedCount = diff.reappearedCount,
                removedCount = removedKeys.size,
                unchangedCount = diff.unchangedCount,
                detailsFetched = details.size,
                isBaseline = isBaseline,
                errorMessage = null,
                warnings = log.warnings
            )

            db.withTransaction {
                jobDao.upsertAll(jobRows)
                if (removedKeys.isNotEmpty()) {
                    jobDao.markRemoved(removedKeys, ChangeState.REMOVED.name, scanId, timestamp)
                }
                detailRows.forEach { jobDao.upsertDetail(it) }
                scanDao.update(summary.toEntity())
                scanDao.insertSnapshotEntries(snapshotRows)
                scanDao.pruneSnapshots(KEEP_SNAPSHOTS)
            }
            db.logDao().pruneKeepingRecentScans(KEEP_LOG_SCANS)

            log.info("Scan #$scanId erfolgreich abgeschlossen (${(now() - startedAt) / 1000} s).")
            log.flush()
            return summary
        } catch (cancel: CancellationException) {
            withContext(NonCancellable) {
                log.warn("Scan #$scanId wurde abgebrochen (App beendet oder Abbruch durch Nutzer). Datenbestand unverändert.")
                finalizeFailure(scanId, trigger, startedAt, ScanStatus.FAILED, L10n.get(R.string.scan_error_cancelled), pagesLoaded, jobsParsed, log)
            }
            throw cancel
        } catch (abort: AbortScan) {
            val status = if (abort.incomplete) ScanStatus.INCOMPLETE else ScanStatus.FAILED
            log.error("Scan #$scanId beendet als ${status.name}: ${abort.reason}")
            log.flush()
            return finalizeFailure(scanId, trigger, startedAt, status, abort.reason, pagesLoaded, jobsParsed, log)
        } catch (e: Exception) {
            val reason = L10n.get(R.string.scan_error_unexpected, "${e.javaClass.simpleName}: ${e.message}")
            log.error("Scan #$scanId abgebrochen. $reason", e)
            log.flush()
            return finalizeFailure(scanId, trigger, startedAt, ScanStatus.FAILED, reason, pagesLoaded, jobsParsed, log)
        }
    }

    private suspend fun finalizeFailure(
        scanId: Long,
        trigger: ScanTrigger,
        startedAt: Long,
        status: ScanStatus,
        reason: String,
        pagesLoaded: Int,
        jobsParsed: Int,
        log: ScanLogger
    ): ScanSummary {
        val summary = ScanSummary(
            scanId = scanId,
            status = status,
            trigger = trigger,
            startedAt = startedAt,
            finishedAt = now(),
            pagesLoaded = pagesLoaded,
            jobsParsed = jobsParsed,
            totalReported = null,
            newCount = 0,
            changedCount = 0,
            reappearedCount = 0,
            removedCount = 0,
            unchangedCount = 0,
            detailsFetched = 0,
            isBaseline = false,
            errorMessage = reason,
            warnings = log.warnings
        )
        // Only the scan row is written: no job, snapshot or detail row is touched.
        runCatching { db.scanDao().update(summary.toEntity()) }
        log.flush()
        return summary
    }

    private fun ScanSummary.toEntity() = ScanEntity(
        scanId = scanId,
        startedAt = startedAt,
        finishedAt = finishedAt,
        status = status.name,
        trigger = trigger.name,
        pagesLoaded = pagesLoaded,
        jobsParsed = jobsParsed,
        totalReported = totalReported,
        newCount = newCount,
        changedCount = changedCount,
        reappearedCount = reappearedCount,
        removedCount = removedCount,
        unchangedCount = unchangedCount,
        detailsFetched = detailsFetched,
        isBaseline = isBaseline,
        errorMessage = errorMessage,
        warningsJson = MapJson.encodeList(warnings)
    )

    private fun toEntity(
        job: ParsedJob,
        state: ChangeState,
        existing: JobEntity?,
        scanId: Long,
        timestamp: Long,
        detailFetched: Boolean
    ): JobEntity {
        val contentChanged = state == ChangeState.NEW || state == ChangeState.CHANGED || state == ChangeState.REAPPEARED
        return JobEntity(
            identityKey = job.identityKey,
            title = job.title,
            linkUrl = job.linkUrl,
            canonicalUrl = job.canonicalUrl,
            applyUrl = job.applyUrl,
            region = job.region,
            employer = job.employer,
            sector = job.sector,
            service = job.service,
            status = job.status,
            careerGroupRaw = job.careerGroupRaw,
            normalizedCareerGroup = job.normalizedCareerGroup,
            workload = job.workload,
            contractType = job.contractType,
            vacancies = job.vacancies,
            applicationDeadline = job.applicationDeadline,
            extraFieldsJson = MapJson.encode(job.extraFields),
            firstSeenAt = existing?.firstSeenAt ?: timestamp,
            lastSeenAt = timestamp,
            lastChangedAt = if (contentChanged) timestamp else existing?.lastChangedAt ?: timestamp,
            active = true,
            contentHash = job.contentHash,
            lastChangeState = state.name,
            lastChangeScanId = scanId,
            detailFetchedAt = if (detailFetched) timestamp else existing?.detailFetchedAt
        )
    }

    private fun toDetailEntity(
        identityKey: String,
        sourceUrl: String,
        kind: LinkKind,
        parsed: ParsedJobDetail,
        timestamp: Long
    ) = JobDetailEntity(
        identityKey = identityKey,
        sourceUrl = sourceUrl,
        fetchedAt = timestamp,
        linkKind = kind.name,
        pageTitle = parsed.pageTitle,
        description = parsed.description,
        contactEmail = parsed.contactEmail,
        contactPhone = parsed.contactPhone,
        note = parsed.note
    )

    private fun describeFetchError(e: PageFetchException): String = when (e.kind) {
        PageFetchException.Kind.DNS -> L10n.get(R.string.scan_error_dns)
        PageFetchException.Kind.TIMEOUT -> L10n.get(R.string.scan_error_timeout, e.attempts)
        PageFetchException.Kind.HTTP -> L10n.get(R.string.scan_error_http, e.message.orEmpty())
        PageFetchException.Kind.EMPTY -> L10n.get(R.string.scan_error_empty)
        PageFetchException.Kind.NOT_HTML -> L10n.get(R.string.scan_error_not_html, e.message.orEmpty())
        PageFetchException.Kind.NO_NETWORK -> L10n.get(R.string.scan_error_no_network)
        PageFetchException.Kind.OTHER -> L10n.get(R.string.scan_error_network, e.message.orEmpty())
    } + " " + L10n.get(R.string.scan_data_unchanged)

    private companion object {
        const val MAX_PAGES = 30
        const val KEEP_SNAPSHOTS = 60
        const val KEEP_LOG_SCANS = 60
    }
}
