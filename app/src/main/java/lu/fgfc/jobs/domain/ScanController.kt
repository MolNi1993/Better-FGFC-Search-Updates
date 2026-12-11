package lu.fgfc.jobs.domain

import lu.fgfc.jobs.R
import lu.fgfc.jobs.i18n.L10n

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import lu.fgfc.jobs.data.remote.NetworkStatus
import lu.fgfc.jobs.data.repo.JobRepository
import lu.fgfc.jobs.data.repo.SettingsRepository
import lu.fgfc.jobs.debug.DebugLog
import lu.fgfc.jobs.work.ScanService

/**
 * Single place that owns "is a scan running". Shared by every screen, the foreground service and
 * the background worker, so two scans can never run at the same time.
 */
class ScanController(
    private val appContext: Context,
    private val engine: ScanEngine,
    private val repository: JobRepository,
    private val settings: SettingsRepository,
    private val network: NetworkStatus,
    private val scope: CoroutineScope
) {

    private val mutex = Mutex()
    private val _state = MutableStateFlow<ScanUiState>(ScanUiState.Idle)
    val state: StateFlow<ScanUiState> = _state.asStateFlow()

    private val _offlineNotice = MutableStateFlow<String?>(null)
    val offlineNotice: StateFlow<String?> = _offlineNotice.asStateFlow()

    @Volatile
    private var runningJob: Job? = null

    val isRunning: Boolean get() = _state.value is ScanUiState.Running

    /** "Jetzt prüfen": runs the scan in a foreground service so it survives leaving the app. */
    fun requestScan(trigger: ScanTrigger = ScanTrigger.MANUAL) {
        if (isRunning) {
            DebugLog.i("Scan", "Scan angefordert ($trigger), läuft aber bereits – ignoriert.")
            return
        }
        if (!network.isOnline()) {
            DebugLog.w("Scan", "Scan angefordert ($trigger), aber keine geprüfte Internetverbindung.")
            _offlineNotice.value = L10n.get(R.string.offline_notice)
            return
        }
        DebugLog.i("Scan", "Scan angefordert ($trigger) – Start im Vordergrunddienst.")
        if (!ScanService.start(appContext, trigger)) {
            scope.launch { runScan(trigger) }
        }
    }

    /**
     * Called when the app is opened: scans only if enabled, online, not already running and no
     * successful scan happened today.
     */
    fun maybeAutoScan() {
        scope.launch {
            repository.recoverInterruptedScans()
            val reason = when {
                !settings.current.autoScanOnOpen -> "deaktiviert"
                isRunning -> "Scan läuft bereits"
                repository.hasSuccessfulScanToday() -> "heute bereits erfolgreich gescannt"
                !network.isOnline() -> "keine Internetverbindung"
                else -> null
            }
            if (reason != null) {
                DebugLog.d("Scan", "Automatischer Scan beim Öffnen übersprungen: $reason.")
                return@launch
            }
            requestScan(ScanTrigger.AUTO_ON_OPEN)
        }
    }

    /** Suspending variant used by the service and the worker. Returns null when a scan is already running. */
    suspend fun runScan(trigger: ScanTrigger): ScanSummary? {
        if (!mutex.tryLock()) return null
        runningJob = currentCoroutineContext()[Job]
        return try {
            _offlineNotice.value = null
            _state.value = ScanUiState.Running(
                ScanProgress(phase = ScanPhase.STARTING, startedAt = System.currentTimeMillis(), fraction = 0f)
            )
            val summary = engine.runScan(trigger) { progress ->
                _state.value = ScanUiState.Running(progress)
            }
            DebugLog.i(
                "Scan",
                "Scan #${summary.scanId} ${summary.status}: ${summary.jobsParsed} Stellen, ${summary.newCount} neu, " +
                    "${summary.changedCount} geändert, ${summary.removedCount} verschwunden" +
                    (summary.errorMessage?.let { " – $it" } ?: "")
            )
            _state.value = ScanUiState.Finished(summary)
            summary
        } catch (e: CancellationException) {
            DebugLog.w("Scan", "Scan abgebrochen.")
            _state.value = ScanUiState.Idle
            throw e
        } finally {
            runningJob = null
            mutex.unlock()
        }
    }

    /** Cancels a running scan (notification action, "App beenden"). The dataset stays untouched. */
    fun cancelRunningScan() {
        val job = runningJob ?: return
        DebugLog.i("Scan", "Laufender Scan wird abgebrochen.")
        job.cancel(CancellationException("Vom Nutzer abgebrochen"))
    }

    fun dismissResult() {
        if (_state.value is ScanUiState.Finished) _state.value = ScanUiState.Idle
    }

    fun dismissOfflineNotice() {
        _offlineNotice.value = null
    }
}
