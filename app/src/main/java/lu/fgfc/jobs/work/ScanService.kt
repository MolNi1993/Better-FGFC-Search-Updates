package lu.fgfc.jobs.work

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import lu.fgfc.jobs.AppVisibility
import lu.fgfc.jobs.FgfcJobsApp
import lu.fgfc.jobs.debug.DebugLog
import lu.fgfc.jobs.domain.ChangeState
import lu.fgfc.jobs.domain.ScanStatus
import lu.fgfc.jobs.domain.ScanTrigger
import lu.fgfc.jobs.domain.ScanUiState

/**
 * Foreground service that carries a scan started from the UI. Thanks to it a scan keeps running
 * when the user switches to another app or turns off the screen; the progress is shown as an
 * ongoing notification with an "Abbrechen" action.
 */
class ScanService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var scanJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val container = FgfcJobsApp.container(this)
        if (intent?.action == ACTION_CANCEL) {
            DebugLog.ui("Benachrichtigung: Scan abbrechen")
            container.scanController.cancelRunningScan()
            if (scanJob?.isActive != true) stopSelfSafely()
            return START_NOT_STICKY
        }

        val started = runCatching {
            ServiceCompat.startForeground(
                this,
                Notifications.ID_SCAN_SERVICE,
                Notifications.scanNotification(this, null, background = false),
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
            )
        }
        if (started.isFailure) {
            DebugLog.w("Dienst", "Vordergrunddienst konnte nicht gestartet werden – Scan läuft ohne Dienst.", started.exceptionOrNull())
        } else {
            DebugLog.i("Dienst", "Vordergrunddienst gestartet (Scan läuft auch bei verlassener App weiter).")
        }

        if (scanJob?.isActive == true) return START_NOT_STICKY

        val trigger = runCatching { ScanTrigger.valueOf(intent?.getStringExtra(EXTRA_TRIGGER) ?: "") }
            .getOrDefault(ScanTrigger.MANUAL)

        scanJob = scope.launch {
            val watcher = launch {
                container.scanController.state.collectLatest { state ->
                    if (state is ScanUiState.Running) {
                        val p = state.progress
                        Notifications.updateProgress(
                            this@ScanService,
                            Notifications.ID_SCAN_SERVICE,
                            Notifications.scanNotification(this@ScanService, p, background = false)
                        )
                        delay(400) // throttle notification updates
                    }
                }
            }
            try {
                val summary = container.scanController.runScan(trigger)
                if (summary != null && summary.status == ScanStatus.SUCCESS && !AppVisibility.isForeground) {
                    val titles = container.repository.titlesOf(summary.scanId, listOf(ChangeState.NEW, ChangeState.REAPPEARED))
                    Notifications.notifyResult(this@ScanService, summary, titles, container.settings.current.notifyChanged)
                }
            } catch (e: Exception) {
                DebugLog.w("Dienst", "Scan im Dienst beendet: ${e.javaClass.simpleName}: ${e.message}")
            } finally {
                watcher.cancel()
                stopSelfSafely()
            }
        }
        return START_NOT_STICKY
    }

    /** Android 15+: a dataSync service has a daily time budget. Stop cleanly when it is used up. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        DebugLog.w("Dienst", "Android hat das Zeitlimit des Vordergrunddienstes erreicht – Scan wird abgebrochen.")
        FgfcJobsApp.container(this).scanController.cancelRunningScan()
        stopSelfSafely()
    }

    private fun stopSelfSafely() {
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    override fun onDestroy() {
        DebugLog.d("Dienst", "Vordergrunddienst beendet.")
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_CANCEL = "lu.fgfc.jobs.action.CANCEL_SCAN"
        private const val EXTRA_TRIGGER = "trigger"

        /** Starts a scan inside the foreground service. Returns false when Android refused it. */
        fun start(context: Context, trigger: ScanTrigger): Boolean = runCatching {
            val intent = Intent(context, ScanService::class.java).putExtra(EXTRA_TRIGGER, trigger.name)
            ContextCompat.startForegroundService(context, intent)
            true
        }.getOrElse {
            DebugLog.w("Dienst", "Start des Vordergrunddienstes verweigert: ${it.javaClass.simpleName}: ${it.message}")
            false
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, ScanService::class.java)) }
        }
    }
}
