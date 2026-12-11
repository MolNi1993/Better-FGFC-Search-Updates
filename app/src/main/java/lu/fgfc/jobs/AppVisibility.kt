package lu.fgfc.jobs

import android.app.Activity
import android.app.Application
import android.os.Bundle
import lu.fgfc.jobs.debug.DebugLog

/** Tracks whether the UI is visible and writes every activity lifecycle step into the debug protocol. */
object AppVisibility : Application.ActivityLifecycleCallbacks {

    @Volatile
    private var started = 0

    val isForeground: Boolean get() = started > 0

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) =
        DebugLog.d("Lebenszyklus", "${activity.javaClass.simpleName}.onCreate (wiederhergestellt: ${savedInstanceState != null})")

    override fun onActivityStarted(activity: Activity) {
        started++
        DebugLog.d("Lebenszyklus", "${activity.javaClass.simpleName}.onStart – App sichtbar")
    }

    override fun onActivityResumed(activity: Activity) = DebugLog.d("Lebenszyklus", "${activity.javaClass.simpleName}.onResume")
    override fun onActivityPaused(activity: Activity) = DebugLog.d("Lebenszyklus", "${activity.javaClass.simpleName}.onPause")

    override fun onActivityStopped(activity: Activity) {
        started = (started - 1).coerceAtLeast(0)
        DebugLog.d("Lebenszyklus", "${activity.javaClass.simpleName}.onStop – App ${if (isForeground) "weiter sichtbar" else "im Hintergrund"}")
        DebugLog.flush()
    }

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

    override fun onActivityDestroyed(activity: Activity) =
        DebugLog.d("Lebenszyklus", "${activity.javaClass.simpleName}.onDestroy (beendet: ${activity.isFinishing})")
}
