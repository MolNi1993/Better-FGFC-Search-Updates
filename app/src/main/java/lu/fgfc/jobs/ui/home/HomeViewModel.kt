package lu.fgfc.jobs.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import lu.fgfc.jobs.AppContainer
import lu.fgfc.jobs.data.db.ScanEntity
import lu.fgfc.jobs.data.repo.AppSettings
import lu.fgfc.jobs.debug.DebugLog
import lu.fgfc.jobs.domain.ScanTrigger
import lu.fgfc.jobs.domain.ScanUiState

data class HomeUiState(
    val lastSuccessfulScan: ScanEntity? = null,
    val activeJobs: Int = 0,
    val scanState: ScanUiState = ScanUiState.Idle,
    val offlineNotice: String? = null,
    val settings: AppSettings = AppSettings(),
    val backgroundWork: WorkInfo? = null
)

class HomeViewModel(private val container: AppContainer) : ViewModel() {

    private val base = combine(
        container.repository.observeLastSuccessfulScan(),
        container.repository.observeActiveCount(),
        container.scanController.state,
        container.scanController.offlineNotice
    ) { lastScan, count, scanState, offline ->
        HomeUiState(lastScan, count, scanState, offline)
    }

    val state: StateFlow<HomeUiState> = combine(
        base,
        container.settings.settings,
        container.scheduler.observe()
    ) { b, settings, work -> b.copy(settings = settings, backgroundWork = work) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun scanNow() {
        DebugLog.ui("Button „Jetzt prüfen“")
        container.scanController.requestScan(ScanTrigger.MANUAL)
    }

    fun cancelScan() {
        DebugLog.ui("Button „Scan abbrechen“")
        container.scanController.cancelRunningScan()
    }

    fun dismissResult() = container.scanController.dismissResult()
    fun dismissOffline() = container.scanController.dismissOfflineNotice()
}
