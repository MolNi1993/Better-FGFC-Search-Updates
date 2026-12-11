package lu.fgfc.jobs.data.parser

/**
 * Every FGFC specific CSS selector lives here and nowhere else.
 *
 * Verified against the live page https://www.fgfc.lu/fr-lu/jobs/ (Umbraco CMS, October 2026):
 * all offers are rendered server side on one page, each in
 *
 * ```
 * div.JobBigBox > div.job-item
 *   div.info a[href] > p.heading                      (title + link to the employer's offer)
 *   div.JobTagsBigBox div.Jobtagbox div.row
 *       label.JobLibelle > b  "Région"                (label)
 *       label.col-md-8        "Centre"                (value)
 *   div.Jobtagbox label.col-md-12  "<b>1</b> poste(s) vacant(s)"
 *   div.application-deadline-box label × 2            ("Date limite de candidature", "14/11/2026")
 *   div.apply-button-group a[href]                    ("Postuler ici")
 * ```
 *
 * Each entry has a primary selector plus looser fallbacks. A fallback hit is reported as a parser
 * warning so that silent drift becomes visible in the scan log.
 */
object FgfcSelectors {

    const val START_URL = "https://www.fgfc.lu/fr-lu/jobs/"
    const val SITE_ORIGIN = "https://www.fgfc.lu"

    // ---- job cards ---------------------------------------------------------
    const val JOB_ITEM = "div.job-item"
    val JOB_ITEM_FALLBACKS = listOf(".JobBigBox > .component-inner", ".JobBigBox", "div:has(> div.row > div.info p.heading)")

    const val TITLE = "p.heading"
    val TITLE_FALLBACKS = listOf(".heading", "h2", "h3", "div.info a")

    const val TITLE_LINK = "div.info a[href]"
    val TITLE_LINK_FALLBACKS = listOf("a:has(p.heading)[href]", "a[href]:not(.btn)")

    const val TAG_BOX = "div.Jobtagbox"
    val TAG_BOX_FALLBACKS = listOf(".Jobtagbox", ".JobTagsBigBox .row")
    const val TAG_LABEL = "label.JobLibelle"
    const val TAG_ROW_LABELS = "label"

    const val DEADLINE_BOX = "div.application-deadline-box"
    val DEADLINE_BOX_FALLBACKS = listOf(".application-deadline-box", ".JobBottomZone")

    const val APPLY_LINK = "div.apply-button-group a[href]"
    val APPLY_LINK_FALLBACKS = listOf(".apply-button-group a[href]", ".JobBottomZone a[href]")

    // ---- page level --------------------------------------------------------
    /** The region/sector filter form proves that this really is the job board page. */
    const val FILTER_FORM = "select#RegionValue, select[name=RegionValue], select#SectorValue"

    /** FGFC currently shows every offer on a single page; pagination is supported defensively. */
    val PAGINATION_NEXT = listOf(
        "a[rel=next][href]",
        ".pagination li.next a[href]",
        ".pagination-next a[href]",
        ".pagination a[aria-label*=uivant][href]",
        ".pagination a[title*=uivant][href]"
    )
    const val PAGINATION_CONTAINER = ".pagination, nav[aria-label*=agination]"
}
