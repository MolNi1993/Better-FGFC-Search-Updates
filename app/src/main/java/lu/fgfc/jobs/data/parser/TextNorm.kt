package lu.fgfc.jobs.data.parser

import java.text.Normalizer

/**
 * Text helpers shared by the FGFC parsers.
 *
 * Values are always stored in their French original. The normalised [key] form exists only so that
 * labels can be *matched* regardless of accents, apostrophe style (' vs U+2019) or spacing.
 */
object TextNorm {

    private val WHITESPACE = Regex("[\\s\\u00A0\\u2007\\u202F\\u200B]+")
    private val COMBINING = Regex("\\p{Mn}+")
    private val NON_KEY = Regex("[^a-z0-9]")
    private val APOSTROPHES = charArrayOf('’', '‘', '´', '`', 'ʼ')

    /** Collapses all whitespace (including non-breaking space) and trims. Blank becomes null. */
    fun clean(raw: String?): String? {
        if (raw == null) return null
        val collapsed = WHITESPACE.replace(raw, " ").trim()
        return collapsed.ifEmpty { null }
    }

    /** Like [clean] but also removes a trailing/leading label colon. */
    fun cleanLabel(raw: String?): String? {
        val c = clean(raw) ?: return null
        return clean(c.trim(':', '：'))
    }

    /**
     * Accent-, apostrophe- and case-insensitive matching key.
     * "Niveau d'études" and "Niveau d’etudes" both become "niveaudetudes".
     */
    fun key(raw: String?): String {
        var s: String = raw ?: return ""
        if (s.isEmpty()) return ""
        for (c in APOSTROPHES) s = s.replace(c, '\'')
        s = Normalizer.normalize(s, Normalizer.Form.NFD)
        s = COMBINING.replace(s, "")
        return NON_KEY.replace(s.lowercase(), "")
    }

    /** Splits "Label: Value" into its two halves. Returns null when there is no separator. */
    fun splitLabelValue(raw: String?): Pair<String, String>? {
        val c = clean(raw) ?: return null
        val idx = c.indexOf(':')
        if (idx <= 0 || idx == c.length - 1) return null
        val label = clean(c.substring(0, idx)) ?: return null
        val value = clean(c.substring(idx + 1)) ?: return null
        return label to value
    }

    /**
     * Accent/case-insensitive form that keeps word boundaries, used by the local full-text search.
     * "Ministère de l'Éducation" becomes "ministere de l'education".
     */
    fun fold(raw: String?): String {
        var s: String = raw ?: return ""
        if (s.isEmpty()) return ""
        for (c in APOSTROPHES) s = s.replace(c, '\'')
        s = Normalizer.normalize(s, Normalizer.Form.NFD)
        s = COMBINING.replace(s, "")
        return WHITESPACE.replace(s.lowercase(), " ").trim()
    }
}
