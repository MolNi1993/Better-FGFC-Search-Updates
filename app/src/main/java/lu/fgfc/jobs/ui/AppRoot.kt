package lu.fgfc.jobs.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import lu.fgfc.jobs.AppContainer
import lu.fgfc.jobs.R
import lu.fgfc.jobs.debug.DebugLog
import lu.fgfc.jobs.debug.DebugPolicy
import lu.fgfc.jobs.domain.JobTab
import lu.fgfc.jobs.ui.debug.DebugFiles
import lu.fgfc.jobs.ui.debug.DebugLogScreen
import lu.fgfc.jobs.ui.detail.JobDetailScreen
import lu.fgfc.jobs.ui.history.HistoryScreen
import lu.fgfc.jobs.ui.home.HomeScreen
import lu.fgfc.jobs.ui.home.HomeViewModel
import lu.fgfc.jobs.ui.jobs.JobsScreen
import lu.fgfc.jobs.ui.jobs.JobsViewModel
import lu.fgfc.jobs.ui.logs.LogsScreen
import lu.fgfc.jobs.ui.settings.SettingsScreen
import lu.fgfc.jobs.ui.settings.SettingsViewModel
import lu.fgfc.jobs.work.Notifications

/** [label] is the German name used in the debug protocol; the screen shows [labelRes]. */
enum class Destination(val label: String, @StringRes val labelRes: Int, @DrawableRes val icon: Int) {
    HOME("Start", R.string.nav_home, R.drawable.ic_home),
    JOBS("Stellen", R.string.nav_jobs, R.drawable.ic_list),
    HISTORY("Verlauf", R.string.nav_history, R.drawable.ic_history),
    SETTINGS("Einstellungen", R.string.nav_settings, R.drawable.ic_settings)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot(
    container: AppContainer,
    requestedTab: String?,
    onTabConsumed: () -> Unit,
    onLanguageChange: (String) -> Unit,
    onExit: (stopBackground: Boolean) -> Unit
) {
    val factory = remember(container) { AppViewModelFactory(container) }
    val homeViewModel: HomeViewModel = viewModel(factory = factory)
    val jobsViewModel: JobsViewModel = viewModel(factory = factory)
    val settingsViewModel: SettingsViewModel = viewModel(factory = factory)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var destination by rememberSaveable { mutableStateOf(Destination.HOME) }
    var detailKey by remember { mutableStateOf<String?>(null) }
    var logsScanId by remember { mutableStateOf<Long?>(null) }
    var showDebugLog by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showExitDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    var debugManual by remember { mutableStateOf(DebugPolicy.manualOn) }

    /** "Eingaben zurücksetzen": search, filters, sorting, tab and the last scan result card. */
    fun resetInputs() {
        DebugLog.ui("Eingaben zurücksetzen")
        jobsViewModel.resetInputs()
        homeViewModel.dismissResult()
        homeViewModel.dismissOffline()
        scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.reset_inputs_done)) }
    }

    val saveCurrentLog = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) scope.launch {
            val message = DebugFiles.copyTo(context, DebugLog.currentFile, uri)
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(requestedTab) {
        val tab = when (requestedTab) {
            Notifications.TAB_NEW -> JobTab.NEW
            Notifications.TAB_CHANGED -> JobTab.CHANGED
            else -> null
        }
        if (tab != null) {
            jobsViewModel.selectTab(tab)
            detailKey = null
            logsScanId = null
            showDebugLog = false
            destination = Destination.JOBS
            onTabConsumed()
        }
    }

    fun navigate(to: Destination) {
        if (destination != to) DebugLog.ui("Navigation → ${to.label}")
        destination = to
    }

    val overlayOpen = detailKey != null || logsScanId != null || showDebugLog
    BackHandler(enabled = overlayOpen) {
        when {
            showDebugLog -> showDebugLog = false
            detailKey != null -> detailKey = null
            logsScanId != null -> logsScanId = null
        }
    }
    BackHandler(enabled = !overlayOpen && destination != Destination.HOME) {
        navigate(Destination.HOME)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (!overlayOpen) {
                TopAppBar(
                    title = {
                        Column {
                            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge)
                            Text(
                                stringResource(destination.labelRes),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                    actions = {
                        IconButton(onClick = { DebugLog.ui("Menü geöffnet"); showMenu = true }) {
                            Icon(painterResource(R.drawable.ic_more_vert), contentDescription = stringResource(R.string.menu))
                        }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_debug_show)) },
                                leadingIcon = { Icon(painterResource(R.drawable.ic_bug), null) },
                                onClick = {
                                    showMenu = false
                                    DebugLog.ui("Menü: Debug-Protokoll anzeigen")
                                    showDebugLog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_debug_share)) },
                                leadingIcon = { Icon(painterResource(R.drawable.ic_share), null) },
                                onClick = {
                                    showMenu = false
                                    DebugLog.ui("Menü: Debug-Protokoll teilen")
                                    DebugFiles.share(context, DebugLog.currentFile)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_debug_save)) },
                                leadingIcon = { Icon(painterResource(R.drawable.ic_save), null) },
                                onClick = {
                                    showMenu = false
                                    DebugLog.ui("Menü: Debug-Protokoll speichern unter")
                                    saveCurrentLog.launch(DebugLog.currentFile?.name ?: "FGFC_Debug.txt")
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        stringResource(
                                            if (debugManual) R.string.menu_debug_manual_off else R.string.menu_debug_manual_on
                                        )
                                    )
                                },
                                leadingIcon = { Icon(painterResource(R.drawable.ic_bug), null) },
                                onClick = {
                                    showMenu = false
                                    val on = !debugManual
                                    DebugLog.setManual(context, on)
                                    debugManual = on
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            context.getString(if (on) R.string.debug_manual_enabled else R.string.debug_manual_disabled)
                                        )
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_history)) },
                                leadingIcon = { Icon(painterResource(R.drawable.ic_history), null) },
                                onClick = {
                                    showMenu = false
                                    navigate(Destination.HISTORY)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.reset_inputs)) },
                                leadingIcon = { Icon(painterResource(R.drawable.ic_reset), null) },
                                onClick = {
                                    showMenu = false
                                    resetInputs()
                                }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.exit_app), color = MaterialTheme.colorScheme.error) },
                                leadingIcon = { Icon(painterResource(R.drawable.ic_power), null, tint = MaterialTheme.colorScheme.error) },
                                onClick = {
                                    showMenu = false
                                    DebugLog.ui("Menü: App beenden")
                                    showExitDialog = true
                                }
                            )
                        }
                    }
                )
            }
        },
        bottomBar = {
            if (!overlayOpen) {
                NavigationBar {
                    Destination.entries.forEach { entry ->
                        NavigationBarItem(
                            selected = destination == entry,
                            onClick = { navigate(entry) },
                            icon = { Icon(painterResource(entry.icon), contentDescription = stringResource(entry.labelRes)) },
                            label = { Text(stringResource(entry.labelRes)) }
                        )
                    }
                }
            }
        }
    ) { insets ->
        Box(Modifier.padding(insets)) {
            when {
                showDebugLog -> DebugLogScreen(
                    snackbarHostState = snackbarHostState,
                    onBack = { showDebugLog = false }
                )

                detailKey != null -> JobDetailScreen(
                    container = container,
                    identityKey = detailKey!!,
                    onBack = { detailKey = null }
                )

                logsScanId != null -> LogsScreen(
                    container = container,
                    scanId = logsScanId!!,
                    onBack = { logsScanId = null }
                )

                else -> when (destination) {
                    Destination.HOME -> HomeScreen(
                        viewModel = homeViewModel,
                        onOpenTab = { tab ->
                            jobsViewModel.selectTab(tab)
                            navigate(Destination.JOBS)
                        },
                        onOpenSettings = { navigate(Destination.SETTINGS) },
                        onOpenDebugLog = { DebugLog.ui("Start: Debug-Protokoll"); showDebugLog = true },
                        onResetInputs = ::resetInputs,
                        onExit = { DebugLog.ui("Start: App beenden"); showExitDialog = true }
                    )

                    Destination.JOBS -> JobsScreen(
                        viewModel = jobsViewModel,
                        snackbarHostState = snackbarHostState,
                        onOpenJob = {
                            DebugLog.ui("Stelle geöffnet: $it")
                            jobsViewModel.markSeen(it)
                            detailKey = it
                        }
                    )

                    Destination.HISTORY -> HistoryScreen(
                        container = container,
                        onOpenLogs = { DebugLog.ui("Scan-Protokoll #$it geöffnet"); logsScanId = it }
                    )

                    Destination.SETTINGS -> SettingsScreen(
                        viewModel = settingsViewModel,
                        container = container,
                        snackbarHostState = snackbarHostState,
                        onOpenLogs = { logsScanId = it },
                        onOpenDebugLog = { showDebugLog = true },
                        onLanguageChange = onLanguageChange,
                        onDebugManualChanged = { debugManual = it }
                    )
                }
            }
        }
    }

    if (showExitDialog) {
        val backgroundOn = container.settings.current.backgroundScan
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            icon = { Icon(painterResource(R.drawable.ic_power), null) },
            title = { Text(stringResource(R.string.exit_title)) },
            text = {
                Text(
                    stringResource(R.string.exit_text) + "\n\n" +
                        stringResource(if (backgroundOn) R.string.exit_text_background_on else R.string.exit_text_background_off)
                )
            },
            confirmButton = {
                TextButton(onClick = { showExitDialog = false; onExit(false) }) { Text(stringResource(R.string.exit_confirm)) }
            },
            dismissButton = {
                Column {
                    if (backgroundOn) {
                        TextButton(onClick = { showExitDialog = false; onExit(true) }) {
                            Text(stringResource(R.string.exit_confirm_background), color = MaterialTheme.colorScheme.error)
                        }
                    }
                    TextButton(onClick = { DebugLog.ui("Beenden abgebrochen"); showExitDialog = false }) { Text(stringResource(R.string.common_cancel)) }
                }
            }
        )
    }
}
