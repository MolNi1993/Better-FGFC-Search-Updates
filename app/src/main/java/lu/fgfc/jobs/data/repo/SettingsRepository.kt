package lu.fgfc.jobs.data.repo

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AppSettings(
    /** Start a scan automatically when the app is opened and today has no successful scan yet. */
    val autoScanOnOpen: Boolean = false,
    /** Opt-in to see the whole baseline as "new". */
    val markAllNewOnFirstImport: Boolean = true,
    /** Load the employer's page (Skeeled, commune website) for new / changed offers. */
    val loadEmployerPages: Boolean = true,
    /** On the very first import the employer pages are skipped unless requested. */
    val fetchDetailsOnBaseline: Boolean = true,
    /** Periodic scan in the background, also while the app is closed. */
    val backgroundScan: Boolean = false,
    /** Interval of the background scan in hours. */
    val backgroundIntervalHours: Int = 6,
    /** Also notify about changed (not only new) offers. */
    val notifyChanged: Boolean = false,
    /** Polite pause between two requests, in milliseconds. */
    val politeDelayMs: Int = 700,
    /** Persisted SAF tree uri of the user's export folder. */
    val outputTreeUri: String? = null,
    /** The notification permission has been asked for once. */
    val askedNotificationPermission: Boolean = false
)

/** Plain SharedPreferences backed settings; no account, no cloud, nothing leaves the device. */
class SettingsRepository(context: Context) {

    private val prefs = context.getSharedPreferences("fgfc_settings", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    val current: AppSettings get() = _settings.value

    private fun read(): AppSettings = AppSettings(
        autoScanOnOpen = prefs.getBoolean(KEY_AUTO_SCAN, false),
        markAllNewOnFirstImport = prefs.getBoolean(KEY_MARK_ALL_NEW, true),
        loadEmployerPages = prefs.getBoolean(KEY_EMPLOYER_PAGES, true),
        fetchDetailsOnBaseline = prefs.getBoolean(KEY_DETAILS_BASELINE, true),
        backgroundScan = prefs.getBoolean(KEY_BACKGROUND, false),
        backgroundIntervalHours = prefs.getInt(KEY_INTERVAL, 6),
        notifyChanged = prefs.getBoolean(KEY_NOTIFY_CHANGED, false),
        politeDelayMs = prefs.getInt(KEY_POLITE_DELAY, 700),
        outputTreeUri = prefs.getString(KEY_OUTPUT_TREE, null),
        askedNotificationPermission = prefs.getBoolean(KEY_ASKED_NOTIF, false)
    )

    fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        prefs.edit()
            .putBoolean(KEY_AUTO_SCAN, next.autoScanOnOpen)
            .putBoolean(KEY_MARK_ALL_NEW, next.markAllNewOnFirstImport)
            .putBoolean(KEY_EMPLOYER_PAGES, next.loadEmployerPages)
            .putBoolean(KEY_DETAILS_BASELINE, next.fetchDetailsOnBaseline)
            .putBoolean(KEY_BACKGROUND, next.backgroundScan)
            .putInt(KEY_INTERVAL, next.backgroundIntervalHours)
            .putBoolean(KEY_NOTIFY_CHANGED, next.notifyChanged)
            .putInt(KEY_POLITE_DELAY, next.politeDelayMs)
            .putString(KEY_OUTPUT_TREE, next.outputTreeUri)
            .putBoolean(KEY_ASKED_NOTIF, next.askedNotificationPermission)
            .apply()
        _settings.value = next
    }

    /** One line for the debug protocol. */
    fun describe(): String = current.let {
        "autoScanOnOpen=${it.autoScanOnOpen}, background=${it.backgroundScan} (alle ${it.backgroundIntervalHours} h), " +
            "employerPages=${it.loadEmployerPages}, detailsOnBaseline=${it.fetchDetailsOnBaseline}, " +
            "markAllNew=${it.markAllNewOnFirstImport}, notifyChanged=${it.notifyChanged}, " +
            "delay=${it.politeDelayMs} ms, exportFolder=${if (it.outputTreeUri != null) "gesetzt" else "App-Ordner"}"
    }

    companion object {
        val INTERVAL_OPTIONS = listOf(1, 3, 6, 12, 24)
        private const val KEY_AUTO_SCAN = "auto_scan_on_open"
        private const val KEY_MARK_ALL_NEW = "mark_all_new_first_import"
        private const val KEY_EMPLOYER_PAGES = "load_employer_pages"
        private const val KEY_DETAILS_BASELINE = "details_on_baseline"
        private const val KEY_BACKGROUND = "background_scan"
        private const val KEY_INTERVAL = "background_interval_hours"
        private const val KEY_NOTIFY_CHANGED = "notify_changed"
        private const val KEY_POLITE_DELAY = "polite_delay_ms"
        private const val KEY_OUTPUT_TREE = "output_tree_uri"
        private const val KEY_ASKED_NOTIF = "asked_notification_permission"
    }
}
