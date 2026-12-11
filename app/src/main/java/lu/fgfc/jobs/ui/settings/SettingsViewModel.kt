package lu.fgfc.jobs.ui.settings

import lu.fgfc.jobs.R
import lu.fgfc.jobs.debug.DebugPolicy
import lu.fgfc.jobs.i18n.L10n

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import lu.fgfc.jobs.AppContainer
import lu.fgfc.jobs.data.repo.AppSettings
import lu.fgfc.jobs.debug.DebugLog

class SettingsViewModel(private val container: AppContainer) : ViewModel() {

    val settings: StateFlow<AppSettings> = container.settings.settings

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private fun change(what: String, transform: (AppSettings) -> AppSettings) {
        container.settings.update(transform)
        DebugLog.ui("Einstellung geändert: $what → ${container.settings.describe()}")
    }

    fun setAutoScanOnOpen(value: Boolean) = change("Beim Öffnen prüfen=$value") { it.copy(autoScanOnOpen = value) }

    fun setMarkAllNewOnFirstImport(value: Boolean) =
        change("Erstimport alles neu=$value") { it.copy(markAllNewOnFirstImport = value) }

    fun setLoadEmployerPages(value: Boolean) =
        change("Arbeitgeberseiten laden=$value") { it.copy(loadEmployerPages = value) }

    fun setFetchDetailsOnBaseline(value: Boolean) =
        change("Arbeitgeberseiten beim Erstimport=$value") { it.copy(fetchDetailsOnBaseline = value) }

    fun setNotifyChanged(value: Boolean) = change("Auch geänderte melden=$value") { it.copy(notifyChanged = value) }

    fun setPoliteDelay(value: Int) {
        container.settings.update { it.copy(politeDelayMs = value.coerceIn(300, 3000)) }
    }

    fun commitPoliteDelay() = DebugLog.ui("Einstellung geändert: Pause=${container.settings.current.politeDelayMs} ms")

    fun setBackgroundScan(value: Boolean) {
        change("Hintergrundscan=$value") { it.copy(backgroundScan = value) }
        val s = container.settings.current
        container.scheduler.apply(value, s.backgroundIntervalHours, reschedule = true)
        _message.value = if (value) {
            L10n.get(R.string.msg_background_on, s.backgroundIntervalHours)
        } else {
            L10n.get(R.string.msg_background_off)
        }
    }

    fun setBackgroundInterval(hours: Int) {
        if (hours == container.settings.current.backgroundIntervalHours) return
        change("Intervall=$hours h") { it.copy(backgroundIntervalHours = hours) }
        if (container.settings.current.backgroundScan) {
            container.scheduler.apply(true, hours, reschedule = true)
            _message.value = L10n.get(R.string.msg_interval, hours)
        }
    }

    fun setOutputTree(uri: String?) {
        change("Ausgabeordner=${if (uri == null) "App-Ordner" else "gewählt"}") { it.copy(outputTreeUri = uri) }
        _message.value = L10n.get(if (uri == null) R.string.msg_folder_reset else R.string.msg_folder_saved)
    }

    fun resetDatabase() {
        viewModelScope.launch {
            DebugLog.ui("Datenbank zurücksetzen (bestätigt)")
            container.repository.resetEverything()
            _message.value = L10n.get(R.string.msg_database_reset)
        }
    }

    /** All settings back to the values of a fresh installation (language and data stay). */
    fun resetSettings() {
        DebugLog.ui("Einstellungen zurücksetzen (bestätigt)")
        val asked = container.settings.current.askedNotificationPermission
        container.settings.update { AppSettings(askedNotificationPermission = asked) }
        container.scheduler.apply(false, container.settings.current.backgroundIntervalHours, reschedule = true)
        DebugPolicy.resetToDefaults(container.appContext)
        DebugLog.enforcePolicy()
        DebugLog.i("Einstellungen", "Auf Standard zurückgesetzt: ${container.settings.describe()}")
        _message.value = L10n.get(R.string.msg_settings_reset)
    }

    fun show(message: String) { _message.value = message }

    fun dismissMessage() { _message.value = null }
}
