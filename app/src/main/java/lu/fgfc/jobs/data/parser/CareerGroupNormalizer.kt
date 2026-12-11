package lu.fgfc.jobs.data.parser

/**
 * Derives a short, filterable career / salary group from the raw FGFC value.
 *
 * Communes write the same thing in many ways: "Groupe de traitement B1", "Carrière B1",
 * "Groupe d'indemnité C1", "Groupe de traitement C2bis", "Carrière E", "Convention collectif SAS" …
 * The raw value is always kept untouched; the normalised form is purely additional.
 */
object CareerGroupNormalizer {

    /** Groups such as A1, A2, B1, C1, C2, C2bis, D1 … and the H3 / H3bis careers of the communes. */
    private val CIVIL = Regex("\\b([A-H])\\s?([1-3])\\s?(BIS)?\\b")

    /** Private-law careers of the communal collective agreements: "Carrière A" … "Carrière H". */
    private val CAREER_LETTER = Regex("CARRI[EÈ]RE\\s+([A-H])\\b")

    const val COLLECTIVE = "Kollektivvertrag"
    const val OTHER = "Sonstige"

    fun normalize(raw: String?): String? {
        val cleaned = TextNorm.clean(raw) ?: return null
        val upper = cleaned.uppercase()
        val civil = CIVIL.findAll(upper)
            .map { m -> m.groupValues[1] + m.groupValues[2] + if (m.groupValues[3].isNotEmpty()) "bis" else "" }
            .distinct()
            .toList()
        if (civil.isNotEmpty()) return civil.joinToString("/")
        CAREER_LETTER.find(upper)?.let { return "Carrière ${it.groupValues[1]}" }
        val folded = TextNorm.fold(cleaned)
        if (folded.contains("convention collecti") || folded.contains("cct")) return COLLECTIVE
        return null
    }

    /** Bucket used by the quick filter: the first group, or [OTHER]. */
    fun bucketOf(normalized: String?): String =
        normalized?.split('/')?.firstOrNull()?.takeIf { it.isNotBlank() } ?: OTHER

    /** Sort key that keeps civil-service groups in their natural order (A1 < A2 < B1 < C1 …). */
    fun sortKey(normalized: String?): String = when {
        normalized == null || normalized == OTHER -> "zz"
        normalized == COLLECTIVE -> "y"
        normalized.startsWith("Carrière") -> "x" + normalized
        else -> normalized
    }
}
