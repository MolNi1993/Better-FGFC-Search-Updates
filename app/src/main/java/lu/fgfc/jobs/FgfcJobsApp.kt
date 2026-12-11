package lu.fgfc.jobs

import android.app.Application
import android.content.Context
import android.os.PowerManager
import android.util.Log
import androidx.work.Configuration
import lu.fgfc.jobs.debug.DebugLog
import lu.fgfc.jobs.i18n.L10n
import lu.fgfc.jobs.i18n.LanguageStore
import lu.fgfc.jobs.work.Notifications

/** WorkManager is initialised on demand with this configuration (see the manifest). */
class FgfcJobsApp : Application(), Configuration.Provider {

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setMinimumLoggingLevel(Log.INFO)
            .build()


    lateinit var appContainer: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        L10n.init(this)
        DebugLog.init(
            this,
            "${BuildConfig.APP_NAME} · ${BuildConfig.APPLICATION_ID} ${BuildConfig.VERSION_NAME} " +
                "(${BuildConfig.VERSION_CODE}, ${BuildConfig.FLAVOR}, ${BuildConfig.BUILD_TYPE})"
        )
        registerActivityLifecycleCallbacks(AppVisibility)
        appContainer = AppContainer(this)
        Notifications.ensureChannels(this)

        val settings = appContainer.settings
        DebugLog.i("Start", "Einstellungen: ${settings.describe()}")
        DebugLog.i("Start", "Umgebung: ${environment()}")
        DebugLog.i("Start", "Sprache der Oberfläche: ${LanguageStore.current(this)}")

        // Keep the WorkManager schedule in sync with the stored preference.
        runCatching {
            appContainer.scheduler.apply(settings.current.backgroundScan, settings.current.backgroundIntervalHours)
        }.onFailure { DebugLog.e("Start", "Hintergrundscan konnte nicht geplant werden", it) }
    }

    private fun environment(): String {
        val pm = getSystemService(PowerManager::class.java)
        val ignoring = runCatching { pm?.isIgnoringBatteryOptimizations(packageName) }.getOrNull()
        val online = runCatching { appContainer.networkStatus.isOnline() }.getOrDefault(false)
        return "online=$online, Benachrichtigungen=${if (Notifications.canPost(this)) "erlaubt" else "nicht erlaubt"}, " +
            "Akku-Optimierung=${when (ignoring) { true -> "aus (uneingeschränkt)"; false -> "aktiv"; null -> "unbekannt" }}, " +
            "Energiesparmodus=${runCatching { pm?.isPowerSaveMode }.getOrNull() ?: "?"}"
    }

    companion object {
        fun container(context: Context): AppContainer =
            (context.applicationContext as FgfcJobsApp).appContainer
    }
}
