package lu.fgfc.jobs.ui

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.os.Process
import lu.fgfc.jobs.AppContainer
import lu.fgfc.jobs.debug.DebugLog
import lu.fgfc.jobs.work.Notifications
import lu.fgfc.jobs.work.ScanService
import kotlin.system.exitProcess

/**
 * "App beenden": stops a running scan, the foreground service and (optionally) the planned
 * background scans, closes the debug session and ends the process completely.
 */
object AppExit {

    fun exit(activity: Activity, container: AppContainer, stopBackground: Boolean) {
        DebugLog.ui("App beenden (Hintergrundscans ${if (stopBackground) "ebenfalls stoppen" else "bleiben aktiv"})")
        runCatching { container.scanController.cancelRunningScan() }
        runCatching { ScanService.stop(activity) }
        if (stopBackground) {
            container.settings.update { it.copy(backgroundScan = false) }
            runCatching { container.scheduler.cancel() }
            DebugLog.i("Beenden", "Hintergrundscans abgemeldet.")
        } else if (container.settings.current.backgroundScan) {
            DebugLog.i("Beenden", "Hintergrundscans bleiben geplant (alle ${container.settings.current.backgroundIntervalHours} h).")
        }
        Notifications.cancelAll(activity)
        DebugLog.endSession("Beendet über „App beenden“")
        activity.finishAndRemoveTask()
        // Give the activity a moment to close, then end the process for a clean, complete exit.
        Handler(Looper.getMainLooper()).postDelayed({
            Process.killProcess(Process.myPid())
            exitProcess(0)
        }, 350)
    }
}
