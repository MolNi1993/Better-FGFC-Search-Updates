package lu.fgfc.jobs.data.export

import lu.fgfc.jobs.R
import lu.fgfc.jobs.i18n.L10n

import lu.fgfc.jobs.data.MapJson
import lu.fgfc.jobs.data.db.JobWithDetail
import lu.fgfc.jobs.domain.JobQuery

/** One labelled line of an exported offer. */
data class ExportField(val label: String, val value: String)

/** One offer prepared for export, shared by the TXT and the PDF writer. */
data class ExportJob(
    val index: Int,
    val title: String,
    val url: String,
    val compactFields: List<ExportField>,
    val detailSections: List<ExportField>
)

data class ExportDocument(
    val title: String,
    val headerLines: List<String>,
    val jobs: List<ExportJob>
)

/** Turns the currently displayed list into the structure both exporters render. */
object ExportContent {

    fun build(
        title: String,
        scanTimestamp: Long?,
        jobs: List<JobWithDetail>,
        detailed: Boolean
    ): ExportDocument {
        val header = buildList {
            if (scanTimestamp != null) add(L10n.get(R.string.export_scan, Dates.dateTime(scanTimestamp)))
            add(L10n.get(R.string.export_count, jobs.size))
            add(L10n.get(R.string.export_created, Dates.dateTime(System.currentTimeMillis())))
            add(L10n.get(R.string.export_source))
        }
        return ExportDocument(
            title = title,
            headerLines = header,
            jobs = jobs.mapIndexed { i, item -> toExportJob(i + 1, item, detailed) }
        )
    }

    private fun toExportJob(index: Int, item: JobWithDetail, detailed: Boolean): ExportJob {
        val j = item.job
        val compact = buildList {
            JobQuery.prettyEmployer(j.employer)?.let { add(ExportField(L10n.get(R.string.fgfc_employer), it)) }
            j.region?.let { add(ExportField(L10n.get(R.string.fgfc_region), it)) }
            j.service?.let { add(ExportField(L10n.get(R.string.fgfc_service), it)) }
            j.status?.let { add(ExportField(L10n.get(R.string.fgfc_status), it)) }
            val group = j.careerGroupRaw?.let { raw ->
                if (j.normalizedCareerGroup != null && j.normalizedCareerGroup != raw) {
                    L10n.get(R.string.export_group_normalized, raw, JobQuery.displayGroup(j.normalizedCareerGroup) ?: "")
                } else raw
            }
            group?.let { add(ExportField(L10n.get(R.string.fgfc_career_group), it)) }
            j.workload?.let { add(ExportField(L10n.get(R.string.fgfc_workload), it)) }
            j.contractType?.let { add(ExportField(L10n.get(R.string.fgfc_contract), it)) }
            j.vacancies?.let { add(ExportField(L10n.get(R.string.fgfc_vacancies), it)) }
            j.applicationDeadline?.let { add(ExportField(L10n.get(R.string.fgfc_deadline), it)) }
            add(ExportField(L10n.get(R.string.sort_discovered), Dates.dateTime(j.firstSeenAt)))
            add(ExportField(L10n.get(R.string.detail_last_seen), Dates.dateTime(j.lastSeenAt)))
        }

        val sections = if (!detailed) emptyList() else buildList {
            j.sector?.let { add(ExportField(L10n.get(R.string.fgfc_sector), it)) }
            j.applyUrl?.takeIf { it != j.linkUrl }?.let { add(ExportField(L10n.get(R.string.export_apply_link), it)) }
            MapJson.decode(j.extraFieldsJson).forEach { (k, v) -> add(ExportField(k, v)) }
            item.detail?.let { d ->
                d.pageTitle?.let { add(ExportField(L10n.get(R.string.export_page_title), it)) }
                d.description?.let { add(ExportField(L10n.get(R.string.export_description), it)) }
                d.note?.let { add(ExportField(L10n.get(R.string.home_note_title), it)) }
                d.contactEmail?.let { add(ExportField(L10n.get(R.string.detail_email), it)) }
                d.contactPhone?.let { add(ExportField(L10n.get(R.string.detail_phone), it)) }
            }
        }

        return ExportJob(
            index = index,
            title = j.title,
            url = j.linkUrl ?: j.applyUrl ?: L10n.get(R.string.export_no_link),
            compactFields = compact,
            detailSections = sections
        )
    }

    fun organisationLine(item: JobWithDetail): String = JobQuery.employerOf(item)
}
