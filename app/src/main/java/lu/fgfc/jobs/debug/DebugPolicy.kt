package lu.fgfc.jobs.debug

import android.content.Context

/**
 * Decides when the debug protocol is written:
 *  - always during the first 24 hours after the app was installed;
 *  - afterwards only during the first minutes after each start of the app (default: 1 minute;
 *    adjustable from 1 minute up to "permanently");
 *  - at any time when it was switched on manually.
 */
object DebugPolicy {

    const val FOREVER = -1
    const val DEFAULT_START_MINUTES = 1
    const val FIRST_DAY_MS = 24L * 60 * 60 * 1000

    /** Choices offered in the settings (minutes after each start; [FOREVER] = permanently). */
    val START_OPTIONS = listOf(1, 5, 15, 30, 60, 180, 720, 1440, FOREVER)

    enum class Reason { MANUAL, PERMANENT, FIRST_DAY, AFTER_START, NONE }

    private const val PREFS = "fgfc_debug_policy"
    private const val KEY_FIRST_RUN = "first_run_at"
    private const val KEY_START_MINUTES = "start_minutes"
    private const val KEY_MANUAL = "manual_on"

    @Volatile
    var firstInstallAt: Long = 0L
        private set

    @Volatile
    var processStartAt: Long = 0L
        private set

    @Volatile
    var startMinutes: Int = DEFAULT_START_MINUTES
        private set

    @Volatile
    var manualOn: Boolean = false
        private set

    @Volatile
    private var initialised = false

    fun init(context: Context, now: Long = System.currentTimeMillis()) {
        processStartAt = now
        val p = prefs(context)
        var firstRun = p.getLong(KEY_FIRST_RUN, 0L)
        if (firstRun == 0L) {
            firstRun = now
            p.edit().putLong(KEY_FIRST_RUN, firstRun).apply()
        }
        val installed = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime
        }.getOrDefault(0L)
        firstInstallAt = if (installed > 0L) minOf(installed, firstRun) else firstRun
        startMinutes = p.getInt(KEY_START_MINUTES, DEFAULT_START_MINUTES)
            .takeIf { it == FOREVER || it > 0 } ?: DEFAULT_START_MINUTES
        manualOn = p.getBoolean(KEY_MANUAL, false)
        initialised = true
    }

    fun reason(now: Long = System.currentTimeMillis()): Reason = when {
        !initialised -> Reason.NONE
        manualOn -> Reason.MANUAL
        startMinutes == FOREVER -> Reason.PERMANENT
        now < firstInstallAt + FIRST_DAY_MS -> Reason.FIRST_DAY
        now < processStartAt + startMinutes * 60_000L -> Reason.AFTER_START
        else -> Reason.NONE
    }

    fun isActive(now: Long = System.currentTimeMillis()): Boolean = reason(now) != Reason.NONE

    /** End of the current protocol window; null when it runs without limit or is off. */
    fun activeUntil(now: Long = System.currentTimeMillis()): Long? {
        val afterStart = if (startMinutes == FOREVER) Long.MAX_VALUE else processStartAt + startMinutes * 60_000L
        return when (reason(now)) {
            Reason.MANUAL, Reason.PERMANENT, Reason.NONE -> null
            Reason.FIRST_DAY -> maxOf(firstInstallAt + FIRST_DAY_MS, afterStart)
            Reason.AFTER_START -> afterStart
        }
    }

    fun setManual(context: Context, on: Boolean) {
        manualOn = on
        prefs(context).edit().putBoolean(KEY_MANUAL, on).apply()
    }

    fun setStartMinutes(context: Context, minutes: Int) {
        startMinutes = minutes
        prefs(context).edit().putInt(KEY_START_MINUTES, minutes).apply()
    }

    fun resetToDefaults(context: Context) {
        setManual(context, false)
        setStartMinutes(context, DEFAULT_START_MINUTES)
    }

    /** One line for the protocol header. */
    fun describe(now: Long = System.currentTimeMillis()): String {
        val window = if (startMinutes == FOREVER) "dauerhaft" else "$startMinutes min nach jedem Start"
        return "Grund=${reason(now)}, Zeitraum=$window, manuell=$manualOn"
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
