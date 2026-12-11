package lu.fgfc.jobs.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import kotlinx.coroutines.flow.MutableStateFlow
import lu.fgfc.jobs.AppContainer
import lu.fgfc.jobs.FgfcJobsApp
import lu.fgfc.jobs.debug.DebugLog
import lu.fgfc.jobs.i18n.LanguageStore
import lu.fgfc.jobs.i18n.LocaleHelper
import lu.fgfc.jobs.ui.language.LanguagePickerScreen
import lu.fgfc.jobs.ui.theme.FgfcTheme
import lu.fgfc.jobs.work.Notifications

class MainActivity : ComponentActivity() {

    private val requestedTab = MutableStateFlow<String?>(null)

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        DebugLog.i("Berechtigung", "Benachrichtigungen ${if (granted) "erlaubt" else "abgelehnt"}.")
    }

    /** The whole interface uses the language chosen in the app, not the system language. */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DebugLog.onActivityCreated(this, coldStart = savedInstanceState == null)
        DebugLog.i("UI", "App geöffnet${intent?.getStringExtra(Notifications.EXTRA_OPEN_TAB)?.let { " über Benachrichtigung (Reiter $it)" } ?: ""}.")
        enableEdgeToEdge()
        val container = FgfcJobsApp.container(this)
        requestedTab.value = intent?.getStringExtra(Notifications.EXTRA_OPEN_TAB)
        val chooseLanguageFirst = LanguageStore.needsFirstStartChoice(this)
        if (chooseLanguageFirst) DebugLog.i("UI", "Erster Start: Sprachauswahl wird angezeigt.")

        setContent {
            FgfcTheme {
                if (chooseLanguageFirst) {
                    LanguagePickerScreen(onChosen = ::changeLanguage)
                } else {
                    val tab by requestedTab.collectAsState()
                    AppRoot(
                        container = container,
                        requestedTab = tab,
                        onTabConsumed = { requestedTab.value = null },
                        onLanguageChange = ::changeLanguage,
                        onExit = { stopBackground -> AppExit.exit(this, container, stopBackground) }
                    )
                }
            }
        }

        if (chooseLanguageFirst) return
        askForNotificationsOnce(container)
        // Scan automatically when today has no successful scan yet.
        if (savedInstanceState == null) container.scanController.maybeAutoScan()
    }

    /** Stores the language and rebuilds the screen in it (also renames the notification channels). */
    private fun changeLanguage(tag: String) {
        DebugLog.ui("Sprache gewählt: $tag")
        LanguageStore.set(this, tag)
        Notifications.ensureChannels(applicationContext)
        recreate()
    }

    private fun askForNotificationsOnce(container: AppContainer) {
        if (Build.VERSION.SDK_INT < 33) return
        if (Notifications.canPost(this)) return
        if (container.settings.current.askedNotificationPermission) return
        container.settings.update { it.copy(askedNotificationPermission = true) }
        DebugLog.i("Berechtigung", "Frage einmalig nach der Benachrichtigungs-Berechtigung.")
        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val tab = intent.getStringExtra(Notifications.EXTRA_OPEN_TAB)
        DebugLog.i("UI", "Neuer Intent${tab?.let { " (Reiter $it)" } ?: ""}.")
        requestedTab.value = tab
    }
}
