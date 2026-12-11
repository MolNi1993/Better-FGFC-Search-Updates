package lu.fgfc.jobs.data.parser

import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.select.Elements

/**
 * Parses the FGFC job board (https://www.fgfc.lu/fr-lu/jobs/).
 *
 * Field values are located by *label*, never by position, so FGFC can reorder or omit fields
 * without breaking the parser. Every selector used here comes from [FgfcSelectors], every label
 * from [FgfcFields].
 *
 * Identity of an offer (FGFC publishes no reference number):
 *  1. employer + specific link (a Skeeled offer, a PDF, a page below the employer's site), or
 *  2. employer + title, when the card has no link or only links to a homepage.
 * Should two cards still collide, the title (and finally a running number) is appended.
 */
class FgfcListParser {

    fun parse(doc: Document): ListPageResult {
        val warnings = mutableListOf<String>()
        val pageUrl = doc.baseUri().ifEmpty { FgfcSelectors.START_URL }

        val cards = selectWithFallback(doc, FgfcSelectors.JOB_ITEM, FgfcSelectors.JOB_ITEM_FALLBACKS, "Stellen-Container", warnings)

        val jobs = ArrayList<ParsedJob>(cards.size)
        val usedKeys = HashSet<String>()
        cards.forEachIndexed { index, card ->
            try {
                val parsed = parseCard(card, pageUrl)
                if (parsed == null) {
                    warnings += "Stelle #${index + 1} ohne Titel übersprungen."
                    return@forEachIndexed
                }
                val job = uniqueIdentity(parsed, usedKeys, warnings)
                usedKeys += job.identityKey
                jobs += job
                job.warnings.forEach { warnings += "Stelle \"${job.title.take(60)}\": $it" }
            } catch (e: Exception) {
                warnings += "Parsingfehler bei Stelle #${index + 1}: ${e.javaClass.simpleName}: ${e.message}"
            }
        }

        return ListPageResult(
            pageUrl = pageUrl,
            jobs = jobs,
            nextPageUrl = findNextPage(doc, pageUrl),
            totalResults = null,
            warnings = warnings,
            structureProblem = detectStructureProblem(doc, jobs.size, cards.size)
        )
    }

    // ------------------------------------------------------------------ card

    private fun parseCard(card: Element, pageUrl: String): ParsedJob? {
        val warnings = mutableListOf<String>()

        val titleEl = card.selectFirst(FgfcSelectors.TITLE)
            ?: FgfcSelectors.TITLE_FALLBACKS.firstNotNullOfOrNull { sel ->
                card.selectFirst(sel)?.also { warnings += "Titel über Ersatz-Selektor \"$sel\" gelesen." }
            }
        val title = TextNorm.clean(titleEl?.text()) ?: return null

        val linkEl = card.selectFirst(FgfcSelectors.TITLE_LINK)
            ?: FgfcSelectors.TITLE_LINK_FALLBACKS.firstNotNullOfOrNull { card.selectFirst(it) }
        val applyEl = card.selectFirst(FgfcSelectors.APPLY_LINK)
            ?: FgfcSelectors.APPLY_LINK_FALLBACKS.firstNotNullOfOrNull { card.selectFirst(it) }

        val applyUrl = UrlNormalizer.absolute(applyEl?.attr("href"), pageUrl)
        val linkUrl = UrlNormalizer.absolute(linkEl?.attr("href"), pageUrl) ?: applyUrl
        val canonicalUrl = UrlNormalizer.canonicalize(linkUrl)
        if (linkUrl == null) warnings += "Kein Link zur Ausschreibung vorhanden."

        val values = LinkedHashMap<JobFieldId, String>()
        val extras = LinkedHashMap<String, String>()

        val boxes = selectWithFallbackOn(card, FgfcSelectors.TAG_BOX, FgfcSelectors.TAG_BOX_FALLBACKS)
        boxes.forEach { box ->
            val labels = box.select(FgfcSelectors.TAG_ROW_LABELS)
            when {
                labels.size >= 2 -> {
                    val labelEl = box.selectFirst(FgfcSelectors.TAG_LABEL) ?: labels[0]
                    val label = TextNorm.cleanLabel(labelEl.text())
                    val value = labels.firstOrNull { it !== labelEl }?.let { TextNorm.clean(it.text()) }
                    if (label != null && value != null) assign(label, value, values, extras)
                    // An empty value ("Groupe de traitement" without text) is normal on FGFC.
                }
                labels.size == 1 -> {
                    val text = TextNorm.clean(labels[0].text())
                    when {
                        text == null -> Unit
                        FgfcFields.VACANCY_LINE.containsMatchIn(text) -> parseVacancies(labels[0])?.let {
                            values[JobFieldId.VACANCIES] = it
                        }
                        else -> TextNorm.splitLabelValue(text)?.let { (l, v) -> assign(l, v, values, extras) }
                            ?: extras.putIfAbsent("Hinweis", text)
                    }
                }
                else -> Unit
            }
        }

        parseDeadline(card)?.let { values.putIfAbsent(JobFieldId.DEADLINE, it) }

        val careerRaw = values[JobFieldId.CAREER_GROUP]
        val job = ParsedJob(
            identityKey = baseIdentity(values[JobFieldId.EMPLOYER], title, canonicalUrl),
            title = title,
            linkUrl = linkUrl,
            canonicalUrl = canonicalUrl,
            applyUrl = applyUrl,
            region = values[JobFieldId.REGION],
            employer = values[JobFieldId.EMPLOYER],
            sector = values[JobFieldId.SECTOR],
            service = values[JobFieldId.SERVICE],
            status = values[JobFieldId.STATUS],
            careerGroupRaw = careerRaw,
            normalizedCareerGroup = CareerGroupNormalizer.normalize(careerRaw),
            workload = values[JobFieldId.WORKLOAD],
            contractType = values[JobFieldId.CONTRACT_TYPE],
            vacancies = values[JobFieldId.VACANCIES],
            applicationDeadline = values[JobFieldId.DEADLINE],
            extraFields = extras,
            warnings = warnings
        )
        if (job.employer == null) warnings += "Kein Arbeitgeber angegeben."
        return job.copy(contentHash = hashOf(job))
    }

    private fun assign(label: String, value: String, values: MutableMap<JobFieldId, String>, extras: MutableMap<String, String>) {
        val field = FgfcFields.fieldFor(label)
        if (field == null) {
            extras.merge(label, value) { old, new -> if (old.contains(new)) old else "$old; $new" }
            return
        }
        val existing = values[field]
        values[field] = when {
            existing == null -> value
            existing == value || existing.contains(value) -> existing
            else -> "$existing; $value"
        }
    }

    /** "<b>1</b> poste(s) vacant(s)" → "1"; "plusieurs poste(s) vacant(s)" → "plusieurs"; no number → null. */
    private fun parseVacancies(label: Element): String? {
        val bold = TextNorm.clean(label.selectFirst("b, strong")?.text())
        if (bold != null) return bold
        val text = TextNorm.clean(label.text()) ?: return null
        val before = TextNorm.clean(text.substringBefore("poste", "")) ?: return null
        return before
    }

    private fun parseDeadline(card: Element): String? {
        val box = card.selectFirst(FgfcSelectors.DEADLINE_BOX)
            ?: FgfcSelectors.DEADLINE_BOX_FALLBACKS.firstNotNullOfOrNull { card.selectFirst(it) }
            ?: return null
        val texts = box.select("label").mapNotNull { TextNorm.clean(it.text()) }
        val labelIdx = texts.indexOfFirst { FgfcFields.fieldFor(it) == JobFieldId.DEADLINE }
        if (labelIdx >= 0 && labelIdx + 1 < texts.size) return texts[labelIdx + 1]
        // Fallback: any date in the box.
        return Regex("\\d{1,2}[./-]\\d{1,2}[./-]\\d{2,4}").find(box.text())?.value
    }

    // ------------------------------------------------------------- identity

    private fun baseIdentity(employer: String?, title: String, canonicalUrl: String?): String {
        val emp = TextNorm.key(employer).ifEmpty { "ohne-arbeitgeber" }
        return if (UrlNormalizer.isSpecific(canonicalUrl)) "$emp|$canonicalUrl"
        else "$emp|t:${TextNorm.key(title)}"
    }

    private fun uniqueIdentity(job: ParsedJob, used: Set<String>, warnings: MutableList<String>): ParsedJob {
        if (job.identityKey !in used) return job
        var candidate = "${job.identityKey}|t:${TextNorm.key(job.title)}"
        var n = 2
        while (candidate in used) candidate = "${job.identityKey}|t:${TextNorm.key(job.title)}|$n".also { n++ }
        warnings += "Zwei Karten mit gleicher Identität (${job.title.take(50)}) – Titel/Laufnummer ergänzt."
        return job.copy(identityKey = candidate)
    }

    /** Content hash over everything that describes the *state* of an offer on the board. */
    private fun hashOf(job: ParsedJob): String = ContentHasher.hashOf(
        buildMap {
            put("title", job.title)
            put("url", job.canonicalUrl)
            put("apply", UrlNormalizer.canonicalize(job.applyUrl))
            put("region", job.region)
            put("employer", job.employer)
            put("sector", job.sector)
            put("service", job.service)
            put("status", job.status)
            put("careerGroup", job.careerGroupRaw)
            put("workload", job.workload)
            put("contract", job.contractType)
            put("vacancies", job.vacancies)
            put("deadline", job.applicationDeadline)
            job.extraFields.forEach { (k, v) -> put("extra:$k", v) }
        }
    )

    // ----------------------------------------------------------- page level

    private fun findNextPage(doc: Document, pageUrl: String): String? {
        for (sel in FgfcSelectors.PAGINATION_NEXT) {
            val a = doc.selectFirst(sel) ?: continue
            val url = UrlNormalizer.absolute(a.attr("href"), pageUrl) ?: continue
            if (UrlNormalizer.canonicalize(url) == UrlNormalizer.canonicalize(pageUrl)) continue
            return url
        }
        return null
    }

    /**
     * Distinguishes "no offers today" from "our selectors stopped matching". Only the latter must
     * abort a scan, because otherwise every known offer would be reported as removed.
     */
    private fun detectStructureProblem(doc: Document, parsedJobs: Int, cards: Int): String? {
        if (parsedJobs > 0) return null
        if (cards > 0) {
            return "Es wurden $cards Stellen-Container gefunden, aber keine Stelle konnte gelesen werden. " +
                "Vermutlich hat FGFC die HTML-Struktur geändert (Selektor \"${FgfcSelectors.TITLE}\")."
        }
        if (doc.select(FgfcSelectors.TITLE).isNotEmpty() || doc.select(".JobBigBox, .JobTagsBigBox").isNotEmpty()) {
            return "Es wurden Stellentitel gefunden, aber kein Stellen-Container (\"${FgfcSelectors.JOB_ITEM}\"). " +
                "Vermutlicher Parser-/Struktur-Fehler."
        }
        if (doc.selectFirst(FgfcSelectors.FILTER_FORM) == null) {
            return "Die geladene Seite sieht nicht wie die FGFC-Stellenbörse aus (Filterformular fehlt). " +
                "Vermutlich Umleitung, Wartungsseite oder geänderte Struktur."
        }
        if (doc.selectFirst(FgfcSelectors.PAGINATION_CONTAINER) != null) {
            return "Die Seite enthält eine Pagination, aber keine lesbaren Stellen. Vermutlicher Parser-/Struktur-Fehler."
        }
        return null
    }

    private fun selectWithFallback(doc: Document, primary: String, fallbacks: List<String>, what: String, warnings: MutableList<String>): Elements {
        val direct = doc.select(primary)
        if (direct.isNotEmpty()) return direct
        for (sel in fallbacks) {
            val alt = doc.select(sel)
            if (alt.isNotEmpty()) {
                warnings += "$what über Ersatz-Selektor \"$sel\" gelesen (primär: \"$primary\")."
                return alt
            }
        }
        return direct
    }

    private fun selectWithFallbackOn(root: Element, primary: String, fallbacks: List<String>): Elements {
        val direct = root.select(primary)
        if (direct.isNotEmpty()) return direct
        for (sel in fallbacks) {
            val alt = root.select(sel)
            if (alt.isNotEmpty()) return alt
        }
        return direct
    }
}
