package lu.fgfc.jobs.data.parser

import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * Best-effort text extraction from the employer's page behind an FGFC offer.
 *
 * The targets are heterogeneous (Skeeled, commune CMS pages, …), so this parser does not rely on
 * site specific selectors: it removes navigation and boilerplate, picks the most content-rich
 * container and keeps headings, paragraphs and list items as readable text.
 */
class ExternalDetailParser {

    fun parse(doc: Document): ParsedJobDetail {
        val warnings = mutableListOf<String>()
        val pageTitle = TextNorm.clean(doc.selectFirst("meta[property=og:title]")?.attr("content"))
            ?: TextNorm.clean(doc.title())

        val emails = doc.select("a[href^=mailto:]").mapNotNull {
            TextNorm.clean(it.attr("href").removePrefix("mailto:").substringBefore('?'))
        }.distinct()
        val phones = doc.select("a[href^=tel:]").mapNotNull { TextNorm.clean(it.attr("href").removePrefix("tel:")) }.distinct()

        val work = doc.clone()
        work.select(REMOVE).remove()
        val root = pickRoot(work)
        val text = root?.let { render(it) }?.take(MAX_CHARS)

        val metaDescription = TextNorm.clean(doc.selectFirst("meta[name=description]")?.attr("content"))
        val description = when {
            !text.isNullOrBlank() && text.length >= 80 -> text
            metaDescription != null -> metaDescription
            !text.isNullOrBlank() -> text
            else -> null
        }
        if (description == null) warnings += "Kein lesbarer Text auf der Arbeitgeberseite gefunden."

        return ParsedJobDetail(
            pageTitle = pageTitle,
            description = description,
            contactEmail = emails.takeIf { it.isNotEmpty() }?.joinToString(", "),
            contactPhone = phones.takeIf { it.isNotEmpty() }?.joinToString(", "),
            warnings = warnings
        )
    }

    private fun pickRoot(doc: Document): Element? {
        for (sel in PREFERRED_ROOTS) {
            val el = doc.selectFirst(sel) ?: continue
            if (el.text().length >= 200) return el
        }
        // Fallback: the block element with the most direct paragraph text.
        return doc.body()?.select("div, section, article")
            ?.maxByOrNull { el -> el.select("> p, > ul > li, > ol > li").sumOf { it.text().length } }
            ?.takeIf { it.text().length >= 120 }
            ?: doc.body()
    }

    private fun render(root: Element): String {
        val lines = ArrayList<String>()
        root.select("h1, h2, h3, h4, h5, p, li, dt, dd, td").forEach { el ->
            // Skip containers whose text is also rendered through a nested match.
            // (Jsoup's select() includes the element itself, hence the identity check.)
            if ((el.tagName() == "li" || el.tagName() == "td") && el.select("p, li").any { it !== el }) return@forEach
            val t = TextNorm.clean(el.text()) ?: return@forEach
            val line = when (el.tagName()) {
                "h1", "h2", "h3", "h4", "h5" -> "\n$t"
                "li" -> "• $t"
                else -> t
            }
            if (lines.lastOrNull() != line) lines += line
        }
        val joined = lines.joinToString("\n").trim()
        return if (joined.length >= 40) joined else TextNorm.clean(root.text()).orEmpty()
    }

    private companion object {
        const val MAX_CHARS = 12_000
        const val REMOVE = "script, style, noscript, template, svg, iframe, nav, header, footer, form, aside, " +
            "button, [role=navigation], [aria-hidden=true], .cookie, .cookies, #cookie, .breadcrumb, .menu, .navbar"
        val PREFERRED_ROOTS = listOf(
            "[class*=job-description]", "[class*=offer-description]", "[class*=description]",
            "main article", "article", "main", "[role=main]", "#content", ".content"
        )
    }
}
