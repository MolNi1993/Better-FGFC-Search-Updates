package lu.fgfc.jobs.data.parser

/** One offer as it appears on the FGFC job board. All values are the untouched French originals. */
data class ParsedJob(
    val identityKey: String,
    val title: String,
    /** The link as published (absolute), used to open the offer. */
    val linkUrl: String?,
    /** Normalised link used for identity. */
    val canonicalUrl: String?,
    val applyUrl: String?,
    val region: String? = null,
    val employer: String? = null,
    val sector: String? = null,
    val service: String? = null,
    val status: String? = null,
    val careerGroupRaw: String? = null,
    val normalizedCareerGroup: String? = null,
    val workload: String? = null,
    val contractType: String? = null,
    val vacancies: String? = null,
    val applicationDeadline: String? = null,
    val extraFields: Map<String, String> = emptyMap(),
    val contentHash: String = "",
    val warnings: List<String> = emptyList()
)

/** Result of parsing exactly one board page. */
data class ListPageResult(
    val pageUrl: String,
    val jobs: List<ParsedJob>,
    val nextPageUrl: String?,
    /** FGFC does not print a total; kept for a possible future counter. */
    val totalResults: Int?,
    val warnings: List<String> = emptyList(),
    /**
     * Non-null when the page clearly *is* the job board but no offer could be extracted.
     * The scan must then abort with a parser/website-structure error instead of reporting every
     * known offer as removed.
     */
    val structureProblem: String? = null
)

/** Text extracted from the employer's page behind an offer (best effort, any website). */
data class ParsedJobDetail(
    val pageTitle: String? = null,
    val description: String? = null,
    val contactEmail: String? = null,
    val contactPhone: String? = null,
    val note: String? = null,
    val warnings: List<String> = emptyList()
) {
    fun isEmpty(): Boolean = pageTitle == null && description == null && contactEmail == null && contactPhone == null
}
