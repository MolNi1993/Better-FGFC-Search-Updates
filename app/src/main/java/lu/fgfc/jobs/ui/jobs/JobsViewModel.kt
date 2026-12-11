package lu.fgfc.jobs.ui.jobs

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import lu.fgfc.jobs.AppContainer
import lu.fgfc.jobs.BuildConfig
import lu.fgfc.jobs.R
import lu.fgfc.jobs.i18n.L10n
import lu.fgfc.jobs.data.db.JobWithDetail
import lu.fgfc.jobs.data.export.ExportContent
import lu.fgfc.jobs.data.export.ExportManager
import lu.fgfc.jobs.data.export.ExportResult
import lu.fgfc.jobs.data.export.PdfExporter
import lu.fgfc.jobs.data.export.TxtExporter
import lu.fgfc.jobs.domain.FilterOptions
import lu.fgfc.jobs.domain.JobFilter
import lu.fgfc.jobs.domain.JobQuery
import lu.fgfc.jobs.domain.JobSort
import lu.fgfc.jobs.domain.JobTab
import lu.fgfc.jobs.debug.DebugLog

data class JobsUiState(
    val tab: JobTab = JobTab.NEW,
    val sort: JobSort = JobSort.DISCOVERED,
    val filter: JobFilter = JobFilter(),
    val query: String = "",
    val jobs: List<JobWithDetail> = emptyList(),
    val options: FilterOptions = FilterOptions(),
    val counts: Map<JobTab, Int> = emptyMap(),
    val lastScanFinishedAt: Long? = null,
    /** identityKey -> time the offer was opened. */
    val seen: Map<String, Long> = emptyMap()
) {
    fun isSeen(item: JobWithDetail): Boolean = JobQuery.isSeen(item, seen)

    /** True when search, filters, sorting or tab differ from the start values. */
    val hasCustomInputs: Boolean
        get() = query.isNotEmpty() || filter.activeCount > 0 || sort != JobSort.DISCOVERED || tab != JobTab.NEW
}

data class ExportFeedback(val message: String, val uri: Uri?, val mime: String)

class JobsViewModel(private val container: AppContainer) : ViewModel() {

    private val tab = MutableStateFlow(JobTab.NEW)
    private val sort = MutableStateFlow(JobSort.DISCOVERED)
    private val filter = MutableStateFlow(JobFilter())
    private val query = MutableStateFlow("")

    private val _exportFeedback = MutableStateFlow<ExportFeedback?>(null)
    val exportFeedback: StateFlow<ExportFeedback?> = _exportFeedback.asStateFlow()

    private val _exporting = MutableStateFlow(false)
    val exporting: StateFlow<Boolean> = _exporting.asStateFlow()

    private val inputs = combine(tab, sort, filter, query) { t, s, f, q -> Inputs(t, s, f, q) }

    val state: StateFlow<JobsUiState> = combine(
        container.repository.observeJobs(),
        container.repository.observeLastSuccessfulScan(),
        container.repository.observeSeen(),
        inputs
    ) { allJobs, lastScan, seen, input ->
        val lastScanId = lastScan?.scanId
        JobsUiState(
            tab = input.tab,
            sort = input.sort,
            filter = input.filter,
            query = input.query,
            jobs = JobQuery.apply(allJobs, input.tab, lastScanId, input.filter, input.sort, input.query, seen),
            options = JobQuery.optionsOf(allJobs.filter { it.job.active }),
            counts = JobTab.entries.associateWith { t ->
                allJobs.count { JobQuery.inTab(it, t, lastScanId) }
            },
            lastScanFinishedAt = lastScan?.finishedAt,
            seen = seen
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), JobsUiState())

    private data class Inputs(val tab: JobTab, val sort: JobSort, val filter: JobFilter, val query: String)

    /** Opening an offer marks it as "Gesehen"; it then moves to the end of the list. */
    fun markSeen(identityKey: String) {
        viewModelScope.launch {
            container.repository.markSeen(identityKey)
            DebugLog.i("Gesehen", "Als gesehen markiert: $identityKey")
        }
    }

    fun selectTab(value: JobTab) { if (tab.value != value) DebugLog.ui("Reiter → ${value.name}"); tab.value = value }
    fun selectSort(value: JobSort) { DebugLog.ui("Sortierung → ${value.name}"); sort.value = value }

    /** Back to the start values: tab "Neu", sorting "Neu entdeckt", no filter, no search. */
    fun resetInputs() {
        DebugLog.ui("Eingaben der Stellenliste zurückgesetzt")
        tab.value = JobTab.NEW
        sort.value = JobSort.DISCOVERED
        filter.value = JobFilter()
        query.value = ""
    }
    fun updateFilter(value: JobFilter) { DebugLog.ui("Filter geändert (${value.activeCount} aktiv)"); filter.value = value }
    fun clearFilter() { DebugLog.ui("Filter zurückgesetzt"); filter.value = JobFilter() }
    fun updateQuery(value: String) { query.value = value }
    fun dismissExportFeedback() { _exportFeedback.value = null }

    fun exportTxt(detailed: Boolean) = export(detailed, pdf = false)
    fun exportPdf(detailed: Boolean) = export(detailed, pdf = true)

    private fun export(detailed: Boolean, pdf: Boolean) {
        if (_exporting.value) return
        DebugLog.ui("Export ${if (pdf) "PDF" else "TXT"} (${if (detailed) "ausführlich" else "kompakt"}) für Reiter ${tab.value.name}")
        viewModelScope.launch {
            _exporting.value = true
            try {
                val snapshot = state.value
                val timestamp = System.currentTimeMillis()
                val document = ExportContent.build(
                    title = L10n.get(snapshot.tab.labelRes) + " " +
                        L10n.get(if (detailed) R.string.export_title_detailed else R.string.export_title_compact),
                    scanTimestamp = snapshot.lastScanFinishedAt,
                    jobs = snapshot.jobs,
                    detailed = detailed
                )
                val kind = kindOf(snapshot.tab)
                val result = if (pdf) {
                    container.exportManager.writePdf(
                        ExportManager.fileName(kind, timestamp, "pdf"),
                        PdfExporter.render(document)
                    )
                } else {
                    container.exportManager.writeText(
                        ExportManager.fileName(kind, timestamp, "txt"),
                        TxtExporter.render(document)
                    )
                }
                when (result) {
                    is ExportResult.Success -> DebugLog.i("Export", "Gespeichert: ${result.displayName} (${result.location}), ${snapshot.jobs.size} Stellen")
                    is ExportResult.Failure -> DebugLog.w("Export", "Fehlgeschlagen: ${result.message}")
                }
                _exportFeedback.value = when (result) {
                    is ExportResult.Success -> ExportFeedback(
                        L10n.get(R.string.export_saved, result.displayName, result.location),
                        result.uri,
                        if (pdf) "application/pdf" else "text/plain"
                    )
                    is ExportResult.Failure -> ExportFeedback(result.message, null, "text/plain")
                }
            } finally {
                _exporting.value = false
            }
        }
    }

    /** Part of the file name (letters only, so it stays a safe file name in every language). */
    private fun kindOf(tab: JobTab): String = L10n.get(
        when (tab) {
            JobTab.NEW -> R.string.file_kind_new
            JobTab.CHANGED -> R.string.file_kind_changed
            JobTab.REAPPEARED -> R.string.file_kind_reappeared
            JobTab.REMOVED -> R.string.file_kind_removed
            JobTab.ALL -> R.string.file_kind_all
        }
    )

    fun shareIntentFor(feedback: ExportFeedback) =
        feedback.uri?.let { container.exportManager.shareIntent(it, feedback.mime, L10n.get(R.string.export_subject, BuildConfig.APP_NAME)) }

    fun openIntentFor(feedback: ExportFeedback) =
        feedback.uri?.let { container.exportManager.openIntent(it, feedback.mime) }
}
