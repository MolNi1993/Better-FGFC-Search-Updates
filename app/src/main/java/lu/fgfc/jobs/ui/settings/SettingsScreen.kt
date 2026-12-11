package lu.fgfc.jobs.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import lu.fgfc.jobs.AppContainer
import androidx.compose.ui.res.stringResource
import lu.fgfc.jobs.BuildConfig
import lu.fgfc.jobs.R
import lu.fgfc.jobs.debug.DebugPolicy
import lu.fgfc.jobs.ui.debug.debugStatus
import lu.fgfc.jobs.ui.language.LanguageSection
import lu.fgfc.jobs.data.repo.SettingsRepository
import lu.fgfc.jobs.debug.DebugLog
import lu.fgfc.jobs.ui.common.ConfirmDialog
import lu.fgfc.jobs.ui.common.Gap
import lu.fgfc.jobs.ui.common.SectionCard
import lu.fgfc.jobs.work.Notifications

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    container: AppContainer,
    snackbarHostState: SnackbarHostState,
    onOpenLogs: (Long) -> Unit,
    onOpenDebugLog: () -> Unit,
    onLanguageChange: (String) -> Unit,
    onDebugManualChanged: (Boolean) -> Unit
) {
    val settings by viewModel.settings.collectAsState()
    val message by viewModel.message.collectAsState()
    val context = LocalContext.current
    var showResetDialog by remember { mutableStateOf(false) }
    var showSettingsResetDialog by remember { mutableStateOf(false) }
    var debugManual by remember { mutableStateOf(DebugPolicy.manualOn) }
    var debugMinutes by remember { mutableIntStateOf(DebugPolicy.startMinutes) }
    var resumeTick by remember { mutableIntStateOf(0) }

    // Re-read system states (battery optimisation, notification permission) when coming back.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumeTick++ }
    val ignoringBattery = remember(resumeTick) {
        runCatching { context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) }
            .getOrNull() == true
    }
    val notificationsAllowed = remember(resumeTick) { Notifications.canPost(context) }

    val lastScanFlow = remember { container.repository.observeRecentScans(1) }
    val lastScans by lastScanFlow.collectAsState(initial = emptyList())

    LaunchedEffect(message) {
        val m = message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(m)
        viewModel.dismissMessage()
    }

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        DebugLog.i("Berechtigung", "Benachrichtigungen ${if (granted) "erlaubt" else "abgelehnt"} (Einstellungen).")
        resumeTick++
    }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            viewModel.setOutputTree(uri.toString())
        }
    }

    fun launch(intent: Intent, what: String) {
        DebugLog.ui(what)
        runCatching { context.startActivity(intent) }
            .onFailure {
                DebugLog.w("UI", "$what nicht möglich", it)
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
                }
            }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        Gap(12)

        LanguageSection(onChange = onLanguageChange)

        Gap(12)
        SectionCard(stringResource(R.string.section_background)) {
            SwitchRow(
                title = stringResource(R.string.set_background_title),
                subtitle = stringResource(R.string.set_background_text),
                checked = settings.backgroundScan,
                onCheckedChange = { enabled ->
                    viewModel.setBackgroundScan(enabled)
                    if (enabled && Build.VERSION.SDK_INT >= 33 && !notificationsAllowed) {
                        notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            )
            if (settings.backgroundScan) {
                Text(stringResource(R.string.set_interval), style = MaterialTheme.typography.bodyMedium)
                Gap(4)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SettingsRepository.INTERVAL_OPTIONS.forEach { h ->
                        FilterChip(
                            selected = settings.backgroundIntervalHours == h,
                            onClick = { viewModel.setBackgroundInterval(h) },
                            label = { Text(if (h == 24) stringResource(R.string.set_interval_daily) else stringResource(R.string.set_interval_hours, h)) }
                        )
                    }
                }
            }
            SwitchRow(
                title = stringResource(R.string.set_notify_changed_title),
                subtitle = stringResource(R.string.set_notify_changed_text),
                checked = settings.notifyChanged,
                onCheckedChange = viewModel::setNotifyChanged
            )
            Gap(4)
            Text(
                stringResource(if (notificationsAllowed) R.string.set_notifications_allowed else R.string.set_notifications_denied),
                style = MaterialTheme.typography.bodySmall
            )
            if (!notificationsAllowed) {
                TextButton(onClick = {
                    if (Build.VERSION.SDK_INT >= 33) notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    else launch(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName), "Benachrichtigungseinstellungen öffnen")
                }) { Text(stringResource(R.string.set_notifications_allow)) }
            }
            Text(
                stringResource(if (ignoringBattery) R.string.set_battery_off else R.string.set_battery_on),
                style = MaterialTheme.typography.bodySmall
            )
            if (!ignoringBattery) {
                TextButton(onClick = {
                    launch(
                        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}")),
                        "Akku-Optimierung ausschalten (Systemdialog)"
                    )
                }) { Text(stringResource(R.string.set_battery_disable)) }
            }
            TextButton(onClick = {
                launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")), "App-Info öffnen")
            }) { Text(stringResource(R.string.set_app_info)) }
            Text(
                stringResource(R.string.set_battery_tip),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Gap(12)
        SectionCard(stringResource(R.string.set_section_scan)) {
            SwitchRow(
                title = stringResource(R.string.set_auto_scan_title),
                subtitle = stringResource(R.string.set_auto_scan_text),
                checked = settings.autoScanOnOpen,
                onCheckedChange = viewModel::setAutoScanOnOpen
            )
            SwitchRow(
                title = stringResource(R.string.set_employer_pages_title),
                subtitle = stringResource(R.string.set_employer_pages_text),
                checked = settings.loadEmployerPages,
                onCheckedChange = viewModel::setLoadEmployerPages
            )
            SwitchRow(
                title = stringResource(R.string.set_baseline_details_title),
                subtitle = stringResource(R.string.set_baseline_details_text),
                checked = settings.fetchDetailsOnBaseline,
                onCheckedChange = viewModel::setFetchDetailsOnBaseline
            )
            SwitchRow(
                title = stringResource(R.string.set_mark_new_title),
                subtitle = stringResource(R.string.set_mark_new_text),
                checked = settings.markAllNewOnFirstImport,
                onCheckedChange = viewModel::setMarkAllNewOnFirstImport
            )
            Gap(8)
            Text(stringResource(R.string.set_delay, settings.politeDelayMs), style = MaterialTheme.typography.bodyMedium)
            Slider(
                value = settings.politeDelayMs.toFloat(),
                onValueChange = { viewModel.setPoliteDelay(it.toInt()) },
                onValueChangeFinished = viewModel::commitPoliteDelay,
                valueRange = 300f..3000f,
                steps = 8
            )
            Text(
                stringResource(R.string.set_delay_text),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Gap(12)
        SectionCard(stringResource(R.string.set_section_output)) {
            Text(
                stringResource(if (settings.outputTreeUri != null) R.string.set_output_set else R.string.set_output_none),
                style = MaterialTheme.typography.bodyMedium
            )
            Gap(4)
            Text(
                stringResource(R.string.set_output_pattern),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Gap(10)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { DebugLog.ui("Ausgabeordner wählen"); folderPicker.launch(null) }) { Text(stringResource(R.string.set_output_choose)) }
                if (settings.outputTreeUri != null) {
                    TextButton(onClick = { viewModel.setOutputTree(null) }) { Text(stringResource(R.string.common_reset)) }
                }
            }
        }

        Gap(12)
        SectionCard(stringResource(R.string.set_section_logs)) {
            Text(
                stringResource(R.string.set_debug_text),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Gap(6)
            Text(debugStatus(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            SwitchRow(
                title = stringResource(R.string.set_debug_manual_title),
                subtitle = stringResource(R.string.set_debug_manual_text),
                checked = debugManual,
                onCheckedChange = { on ->
                    DebugLog.setManual(context, on)
                    debugManual = on
                    onDebugManualChanged(on)
                }
            )
            Text(stringResource(R.string.set_debug_period), style = MaterialTheme.typography.bodyMedium)
            Gap(4)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DebugPolicy.START_OPTIONS.forEach { minutes ->
                    FilterChip(
                        selected = debugMinutes == minutes,
                        onClick = {
                            DebugLog.setStartMinutes(context, minutes)
                            debugMinutes = minutes
                        },
                        label = { Text(debugPeriodLabel(minutes)) }
                    )
                }
            }
            Gap(8)
            OutlinedButton(onClick = { DebugLog.ui("Einstellungen: Debug-Protokolle"); onOpenDebugLog() }) {
                Text(stringResource(R.string.set_debug_open))
            }
            Gap(10)
            Text(
                stringResource(R.string.set_scan_log_text),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Gap(8)
            val latest = lastScans.firstOrNull()
            if (latest != null) {
                OutlinedButton(onClick = { onOpenLogs(latest.scanId) }) {
                    Text(stringResource(R.string.set_last_scan_log, latest.scanId))
                }
            } else {
                Text(stringResource(R.string.set_no_scan_logs), style = MaterialTheme.typography.bodySmall)
            }
        }

        Gap(12)
        SectionCard(stringResource(R.string.set_section_privacy)) {
            Text(
                stringResource(R.string.set_privacy_text),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Gap(12)
        SectionCard(stringResource(R.string.set_section_reset)) {
            Text(
                stringResource(R.string.set_reset_settings_text),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Gap(8)
            OutlinedButton(onClick = { showSettingsResetDialog = true }) { Text(stringResource(R.string.set_reset_settings)) }
            Gap(12)
            Text(
                stringResource(R.string.set_reset_db_text),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Gap(8)
            OutlinedButton(onClick = { showResetDialog = true }) { Text(stringResource(R.string.set_reset_db)) }
        }

        Gap(12)
        SectionCard(stringResource(R.string.set_section_about)) {
            Text("${stringResource(R.string.app_name)} ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyMedium)
            Text(
                stringResource(R.string.set_about_text),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Gap(28)
    }

    if (showResetDialog) {
        ConfirmDialog(
            title = stringResource(R.string.set_reset_db_title),
            text = stringResource(R.string.set_reset_db_dialog),
            confirmLabel = stringResource(R.string.set_reset_db_confirm),
            onConfirm = {
                showResetDialog = false
                viewModel.resetDatabase()
            },
            onDismiss = { showResetDialog = false }
        )
    }

    if (showSettingsResetDialog) {
        ConfirmDialog(
            title = stringResource(R.string.set_reset_settings_title),
            text = stringResource(R.string.set_reset_settings_dialog),
            confirmLabel = stringResource(R.string.common_reset),
            onConfirm = {
                showSettingsResetDialog = false
                viewModel.resetSettings()
                debugManual = DebugPolicy.manualOn
                debugMinutes = DebugPolicy.startMinutes
                onDebugManualChanged(debugManual)
            },
            onDismiss = { showSettingsResetDialog = false }
        )
    }
}

@Composable
private fun debugPeriodLabel(minutes: Int): String = when {
    minutes == DebugPolicy.FOREVER -> stringResource(R.string.set_debug_forever)
    minutes >= 60 -> stringResource(R.string.set_debug_hours, minutes / 60)
    else -> stringResource(R.string.set_debug_minutes, minutes)
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
