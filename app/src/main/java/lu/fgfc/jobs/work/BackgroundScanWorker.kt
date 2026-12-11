package lu.fgfc.jobs.work

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import lu.fgfc.jobs.FgfcJobsApp
import lu.fgfc.jobs.debug.DebugLog
import lu.fgfc.jobs.domain.ChangeState
import lu.fgfc.jobs.domain.ScanStatus
import lu.fgfc.jobs.domain.ScanTrigger
import lu.fgfc.jobs.domain.ScanUiState
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Periodic background scan (WorkManager). Runs while the app is closed and survives reboots.
 * Android decides the exact moment, so the app never promises an exact time.
 */
class BackgroundScanWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = FgfcJobsApp.container(applicationContext)
        DebugLog.i("Hintergrund", "Hintergrundscan ausgelöst (Versuch ${runAttemptCount + 1}, Arbeits-ID $id).")
        if (!container.settings.current.backgroundScan) {
            DebugLog.i("Hintergrund", "Hintergrundscan ist deaktiviert – nichts zu tun.")
            return Result.success()
        }
        if (!container.networkStatus.isOnline()) {
            DebugLog.w("Hintergrund", "Keine geprüfte Internetverbindung – neuer Versuch später.")
            return if (runAttemptCount < 3) Result.retry() else Result.success()
        }

        // Run as a foreground job when Android allows it (more robust against being killed).
        val foreground = runCatching { setForeground(getForegroundInfo()) }
            .onSuccess { DebugLog.d("Hintergrund", "Läuft als Vordergrund-Job mit Benachrichtigung.") }
            .onFailure { DebugLog.d("Hintergrund", "Vordergrund-Job nicht erlaubt (${it.javaClass.simpleName}) – läuft als normaler Hintergrundjob.") }
            .isSuccess

        val summary = coroutineScope {
            // Percentage, step and remaining time in the ongoing notification of the foreground job.
            val watcher = if (!foreground) null else launch {
                container.scanController.state.collectLatest { state ->
                    if (state is ScanUiState.Running) {
                        Notifications.updateProgress(
                            applicationContext,
                            Notifications.ID_BACKGROUND_WORK,
                            Notifications.scanNotification(applicationContext, state.progress, background = true)
                        )
                        delay(400)
                    }
                }
            }
            try {
                container.scanController.runScan(ScanTrigger.BACKGROUND)
            } finally {
                watcher?.cancel()
            }
        }
        if (summary == null) {
            DebugLog.i("Hintergrund", "Es lief bereits ein Scan – übersprungen.")
            return Result.success()
        }

        return when (summary.status) {
            ScanStatus.SUCCESS -> {
                val titles = container.repository.titlesOf(summary.scanId, listOf(ChangeState.NEW, ChangeState.REAPPEARED))
                Notifications.notifyResult(applicationContext, summary, titles, container.settings.current.notifyChanged)
                DebugLog.i("Hintergrund", "Hintergrundscan erfolgreich: ${summary.newCount} neu, ${summary.changedCount} geändert, ${summary.removedCount} verschwunden.")
                Result.success()
            }
            // Retry later; the local dataset was left untouched.
            ScanStatus.FAILED, ScanStatus.INCOMPLETE -> {
                DebugLog.w("Hintergrund", "Hintergrundscan ${summary.status}: ${summary.errorMessage}")
                if (runAttemptCount < 3) Result.retry() else Result.success()
            }
            ScanStatus.RUNNING -> Result.success()
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val notification = Notifications.scanNotification(applicationContext, null, background = true)
        return if (Build.VERSION.SDK_INT >= 29) {
            ForegroundInfo(Notifications.ID_BACKGROUND_WORK, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(Notifications.ID_BACKGROUND_WORK, notification)
        }
    }
}
