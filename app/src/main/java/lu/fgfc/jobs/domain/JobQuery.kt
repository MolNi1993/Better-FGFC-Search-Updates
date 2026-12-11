package lu.fgfc.jobs.domain

import androidx.annotation.StringRes
import lu.fgfc.jobs.R
import lu.fgfc.jobs.data.db.JobWithDetail
import lu.fgfc.jobs.data.parser.CareerGroupNormalizer
import lu.fgfc.jobs.data.parser.TextNorm
import lu.fgfc.jobs.i18n.L10n
import java.time.LocalDate
import java.time.format.DateTimeFormatter

enum class JobTab(@StringRes val labelRes: Int) {
    NEW(R.string.tab_new),
    CHANGED(R.string.tab_changed),
    REAPPEARED(R.string.tab_reappeared),
    REMOVED(R.string.tab_removed),
    ALL(R.string.tab_all)
}

enum class JobSort(@StringRes val labelRes: Int) {
    DISCOVERED(R.string.sort_discovered),
    DEADLINE(R.string.sort_deadline),
    TITLE(R.string.sort_title),
    EMPLOYER(R.string.sort_employer),
    REGION(R.string.sort_region),
    CAREER_GROUP(R.string.sort_career_group)
}

enum class WorkloadKind(@StringRes val labelRes: Int) {
    FULL_TIME(R.string.workload_full),
    PART_TIME(R.string.workload_part),
    OTHER(R.string.workload_other);

    companion object {
        private val HOURS = Regex("(\\d{1,2})\\s*(h|heures?)\\b")

        fun of(workload: String?): WorkloadKind {
            val folded = TextNorm.fold(workload)
            if (folded.isEmpty()) return OTHER
            val partial = folded.contains("partiel") || Regex("\\b\\d{1,3}\\s?%").containsMatchIn(folded)
            val full = folded.contains("plein") || folded.contains("complet")
            if (partial && full) return OTHER
            if (partial) return PART_TIME
            if (full) return FULL_TIME
            HOURS.find(folded)?.groupValues?.get(1)?.toIntOrNull()?.let { h ->
                return if (h >= 40) FULL_TIME else PART_TIME
            }
            return OTHER
        }
    }
}

/** Deadline buckets for a quick filter. */
enum class DeadlineKind(@StringRes val labelRes: Int) {
    OPEN(R.string.deadline_open),
    SOON(R.string.deadline_soon),
    PASSED(R.string.deadline_passed),
    NONE(R.string.deadline_none)
}

/** All filters are additive sets; an empty set means "no restriction". Filters combine with AND. */
data class JobFilter(
    val regions: Set<String> = emptySet(),
    val employers: Set<String> = emptySet(),
    val sectors: Set<String> = emptySet(),
    val services: Set<String> = emptySet(),
    val statuses: Set<String> = emptySet(),
    val careerGroups: Set<String> = emptySet(),
    val contractTypes: Set<String> = emptySet(),
    val workloadKinds: Set<WorkloadKind> = emptySet(),
    val deadlineKinds: Set<DeadlineKind> = emptySet()
) {
    val activeCount: Int
        get() = regions.size + employers.size + sectors.size + services.size + statuses.size +
            careerGroups.size + contractTypes.size + workloadKinds.size + deadlineKinds.size

    fun isEmpty(): Boolean = activeCount == 0
}

/** The distinct values currently present in the database, used to build the filter sheet. */
data class FilterOptions(
    val regions: List<String> = emptyList(),
    val employers: List<String> = emptyList(),
    val sectors: List<String> = emptyList(),
    val services: List<String> = emptyList(),
    val statuses: List<String> = emptyList(),
    val careerGroups: List<String> = emptyList(),
    val contractTypes: List<String> = emptyList()
)

/**
 * Pure, side-effect free selection of jobs. Everything happens on the local database content; the
 * search never triggers an FGFC request.
 */
object JobQuery {

    private val DEADLINE_FORMATS = listOf(
        DateTimeFormatter.ofPattern("d/M/yyyy"),
        DateTimeFormatter.ofPattern("d.M.yyyy"),
        DateTimeFormatter.ofPattern("d-M-yyyy"),
        DateTimeFormatter.ofPattern("yyyy-M-d"),
        DateTimeFormatter.ofPattern("d/M/yy")
    )

    fun tabOf(job: JobWithDetail, lastSuccessfulScanId: Long?): JobTab? {
        val state = ChangeState.fromName(job.job.lastChangeState)
        val fromLastScan = lastSuccessfulScanId != null && job.job.lastChangeScanId == lastSuccessfulScanId
        return when {
            !fromLastScan -> null
            state == ChangeState.NEW -> JobTab.NEW
            state == ChangeState.CHANGED -> JobTab.CHANGED
            state == ChangeState.REAPPEARED -> JobTab.REAPPEARED
            state == ChangeState.REMOVED -> JobTab.REMOVED
            else -> null
        }
    }

    fun inTab(job: JobWithDetail, tab: JobTab, lastSuccessfulScanId: Long?): Boolean = when (tab) {
        JobTab.ALL -> job.job.active
        JobTab.REMOVED -> !job.job.active && tabOf(job, lastSuccessfulScanId) == JobTab.REMOVED
        else -> job.job.active && tabOf(job, lastSuccessfulScanId) == tab
    }

    fun apply(
        jobs: List<JobWithDetail>,
        tab: JobTab,
        lastSuccessfulScanId: Long?,
        filter: JobFilter,
        sort: JobSort,
        query: String,
        seen: Map<String, Long> = emptyMap(),
        today: LocalDate = LocalDate.now()
    ): List<JobWithDetail> {
        val needle = TextNorm.fold(query)
        val terms = needle.split(' ').filter { it.isNotBlank() }
        val filtered = jobs.asSequence()
            .filter { inTab(it, tab, lastSuccessfulScanId) }
            .filter { matches(it, filter, today) }
            .filter { item -> terms.isEmpty() || searchBlob(item).let { blob -> terms.all { blob.contains(it) } } }
            .toList()
        // Offers the user has already opened go to the end of the list, each part in the chosen order.
        val (seenJobs, unseenJobs) = filtered.partition { isSeen(it, seen) }
        return sort(unseenJobs, sort) + sort(seenJobs, sort)
    }

    /**
     * True when the user opened the offer and FGFC has not changed it since. A changed offer
     * counts as unseen again so that the change is not overlooked.
     */
    fun isSeen(item: JobWithDetail, seen: Map<String, Long>): Boolean {
        val at = seen[item.job.identityKey] ?: return false
        return at >= item.job.lastChangedAt
    }

    private fun matches(item: JobWithDetail, f: JobFilter, today: LocalDate): Boolean {
        val j = item.job
        if (f.regions.isNotEmpty() && j.region !in f.regions) return false
        if (f.employers.isNotEmpty() && j.employer !in f.employers) return false
        if (f.sectors.isNotEmpty() && j.sector !in f.sectors) return false
        if (f.services.isNotEmpty() && j.service !in f.services) return false
        if (f.statuses.isNotEmpty() && j.status !in f.statuses) return false
        if (f.careerGroups.isNotEmpty() &&
            CareerGroupNormalizer.bucketOf(j.normalizedCareerGroup) !in f.careerGroups
        ) return false
        if (f.contractTypes.isNotEmpty() && contractBucket(j.contractType) !in f.contractTypes) return false
        if (f.workloadKinds.isNotEmpty() && WorkloadKind.of(j.workload) !in f.workloadKinds) return false
        if (f.deadlineKinds.isNotEmpty() && deadlineKindOf(item, today) !in f.deadlineKinds) return false
        return true
    }

    /** "CDD 12 mois" and "CDD" are one filter value. */
    fun contractBucket(raw: String?): String? {
        val c = TextNorm.clean(raw) ?: return null
        val folded = TextNorm.fold(c)
        return when {
            folded.startsWith("cdi") -> "CDI"
            folded.startsWith("cdd") -> "CDD"
            folded.contains("etudiant") -> STUDENT_CONTRACT
            else -> c
        }
    }

    fun deadlineKindOf(item: JobWithDetail, today: LocalDate = LocalDate.now()): DeadlineKind {
        val d = deadlineOf(item) ?: return DeadlineKind.NONE
        return when {
            d.isBefore(today) -> DeadlineKind.PASSED
            !d.isAfter(today.plusDays(7)) -> DeadlineKind.SOON
            else -> DeadlineKind.OPEN
        }
    }

    private fun sort(jobs: List<JobWithDetail>, sort: JobSort): List<JobWithDetail> = when (sort) {
        JobSort.DISCOVERED -> jobs.sortedWith(
            compareByDescending<JobWithDetail> { it.job.firstSeenAt }.thenBy { TextNorm.fold(it.job.title) }
        )
        JobSort.DEADLINE -> jobs.sortedWith(
            compareBy(
                { deadlineOf(it) == null },
                { deadlineOf(it) ?: LocalDate.MAX },
                { TextNorm.fold(it.job.title) }
            )
        )
        JobSort.TITLE -> jobs.sortedBy { TextNorm.fold(it.job.title) }
        JobSort.EMPLOYER -> jobs.sortedWith(
            compareBy({ TextNorm.fold(employerOf(it)) }, { TextNorm.fold(it.job.title) })
        )
        JobSort.REGION -> jobs.sortedWith(
            compareBy({ it.job.region == null }, { TextNorm.fold(it.job.region) }, { TextNorm.fold(employerOf(it)) })
        )
        JobSort.CAREER_GROUP -> jobs.sortedWith(
            compareBy(
                { CareerGroupNormalizer.sortKey(it.job.normalizedCareerGroup) },
                { TextNorm.fold(it.job.title) }
            )
        )
    }

    /** Filter value for student contracts (French, like CDI / CDD). */
    const val STUDENT_CONTRACT = "Contrat étudiant"

    /** Shows the two internal career-group buckets in the interface language. */
    fun displayGroup(value: String?): String? = when (value) {
        CareerGroupNormalizer.COLLECTIVE -> L10n.get(R.string.group_collective)
        CareerGroupNormalizer.OTHER -> L10n.get(R.string.group_other)
        else -> value
    }

    /** "ADMINISTRATION COMMUNALE MAMER" → "Administration communale Mamer" for display. */
    fun employerOf(item: JobWithDetail): String = prettyEmployer(item.job.employer) ?: "—"

    fun prettyEmployer(raw: String?): String? {
        val c = TextNorm.clean(raw) ?: return null
        if (c != c.uppercase()) return c
        return c.lowercase().split(' ').joinToString(" ") { word ->
            word.split('-').joinToString("-") { part -> part.replaceFirstChar { it.titlecase() } }
        }.replace("Administration Communale", "Administration communale")
            .replace("Syndicat Intercommunal", "Syndicat intercommunal")
    }

    fun deadlineOf(item: JobWithDetail): LocalDate? = parseDeadline(item.job.applicationDeadline)

    fun parseDeadline(raw: String?): LocalDate? {
        val text = TextNorm.clean(raw) ?: return null
        val candidate = Regex("\\d{1,4}[./-]\\d{1,2}[./-]\\d{2,4}").find(text)?.value ?: return null
        for (fmt in DEADLINE_FORMATS) {
            runCatching { return LocalDate.parse(candidate, fmt) }
        }
        return null
    }

    private fun searchBlob(item: JobWithDetail): String {
        val j = item.job
        val d = item.detail
        return TextNorm.fold(
            listOfNotNull(
                j.title, j.employer, j.region, j.sector, j.service, j.status, j.careerGroupRaw,
                j.normalizedCareerGroup, j.workload, j.contractType, j.applicationDeadline,
                d?.pageTitle, d?.description, d?.contactEmail
            ).joinToString(" ")
        )
    }

    fun optionsOf(jobs: List<JobWithDetail>): FilterOptions {
        fun distinct(selector: (JobWithDetail) -> String?): List<String> =
            jobs.asSequence()
                .mapNotNull { TextNorm.clean(selector(it)) }
                .distinct()
                .sortedBy { TextNorm.fold(it) }
                .toList()

        val groups = jobs.map { CareerGroupNormalizer.bucketOf(it.job.normalizedCareerGroup) }
            .distinct()
            .sortedBy { CareerGroupNormalizer.sortKey(it) }

        return FilterOptions(
            regions = distinct { it.job.region },
            employers = distinct { it.job.employer },
            sectors = distinct { it.job.sector },
            services = distinct { it.job.service },
            statuses = distinct { it.job.status },
            careerGroups = groups,
            contractTypes = distinct { contractBucket(it.job.contractType) }
        )
    }
}
