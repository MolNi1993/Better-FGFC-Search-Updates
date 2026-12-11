package lu.fgfc.jobs.ui.debug

import androidx.compose.runtime.produceState
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.delay
import lu.fgfc.jobs.debug.DebugPolicy

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lu.fgfc.jobs.R
import lu.fgfc.jobs.data.export.Dates
import lu.fgfc.jobs.debug.DebugLog
import lu.fgfc.jobs.ui.common.ConfirmDialog
import lu.fgfc.jobs.ui.common.EmptyState
import lu.fgfc.jobs.ui.common.Gap
import java.io.File

/**
 * Lists the session protocols (one .txt per use of the app) and shows a selected one.
 * Every protocol can be shared, saved anywhere ("Speichern unter …") or opened in another app.
 */
@Composable
fun DebugLogScreen(
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    var files by remember { mutableStateOf<List<File>>(emptyList()) }
    var selected by remember { mutableStateOf<File?>(null) }
    var confirmDeleteAll by remember { mutableStateOf(false) }

    LaunchedEffect(refresh) {
        files = withContext(Dispatchers.IO) { DebugLog.flush(); DebugLog.listFiles(context) }
    }

    val saveAs = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val file = selected ?: DebugLog.currentFile
        if (uri != null) scope.launch { snackbarHostState.showSnackbar(DebugFiles.copyTo(context, file, uri)) }
    }

    val current = selected
    if (current != null) {
        DebugFileViewer(
            file = current,
            isCurrent = DebugLog.isOpen(current),
            onBack = { selected = null; refresh++ },
            onShare = { DebugFiles.share(context, current) },
            onSave = { saveAs.launch(current.name) },
            onOpen = { DebugFiles.open(context, current) },
            onDelete = {
                val ok = DebugLog.delete(current)
                scope.launch { snackbarHostState.showSnackbar(context.getString(if (ok) R.string.debug_deleted else R.string.debug_cannot_delete)) }
                if (ok) { selected = null; refresh++ }
            }
        )
        return
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.common_back)) }
            Text(stringResource(R.string.debug_title), style = MaterialTheme.typography.titleLarge)
        }
        Text(
            stringResource(R.string.debug_intro) + "\n" + debugStatus(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Gap(8)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            OutlinedButton(onClick = { DebugLog.currentFile?.let { selected = it } }) { Text(stringResource(R.string.debug_show_current)) }
            OutlinedButton(onClick = { DebugFiles.share(context, DebugLog.currentFile) }) { Text(stringResource(R.string.debug_share_current)) }
            OutlinedButton(onClick = {
                scope.launch {
                    val zip = DebugFiles.zipAll(context)
                    if (zip != null) DebugFiles.shareZip(context, zip) else snackbarHostState.showSnackbar(context.getString(R.string.debug_none))
                }
            }) { Text(stringResource(R.string.debug_share_zip)) }
            OutlinedButton(onClick = { confirmDeleteAll = true }) { Text(stringResource(R.string.debug_delete_old)) }
        }
        Gap(8)
        if (files.isEmpty()) {
            EmptyState(stringResource(R.string.debug_empty))
            return@Column
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(files, key = { it.name }) { file ->
                val isCurrent = DebugLog.isOpen(file)
                Card(
                    onClick = { DebugLog.ui("Debug-Protokoll ${file.name} geöffnet"); selected = file },
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(file.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${Dates.dateTimeSeconds(file.lastModified())} · ${formatSize(file.length())}" +
                                if (isCurrent) " · " + stringResource(R.string.debug_current_session) else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            item { Gap(24) }
        }
    }

    if (confirmDeleteAll) {
        ConfirmDialog(
            title = stringResource(R.string.debug_delete_old_title),
            text = stringResource(R.string.debug_delete_old_text),
            confirmLabel = stringResource(R.string.common_delete),
            onConfirm = {
                confirmDeleteAll = false
                val n = DebugLog.deleteAllExceptCurrent(context)
                DebugLog.ui("Alte Debug-Protokolle gelöscht ($n)")
                refresh++
                scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.debug_deleted_count, n)) }
            },
            onDismiss = { confirmDeleteAll = false }
        )
    }
}

@Composable
private fun DebugFileViewer(
    file: File,
    isCurrent: Boolean,
    onBack: () -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    var lines by remember(file) { mutableStateOf<List<String>?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()

    LaunchedEffect(file, reload) {
        lines = withContext(Dispatchers.IO) {
            DebugLog.flush()
            runCatching { file.readLines(Charsets.UTF_8) }.getOrElse { listOf("${it.javaClass.simpleName}: ${it.message}") }
        }
        if (isCurrent) lines?.let { if (it.isNotEmpty()) listState.scrollToItem(it.size - 1) }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.common_back)) }
            Column(Modifier.weight(1f)) {
                Text(file.name, style = MaterialTheme.typography.titleSmall)
                Text(
                    (if (isCurrent) stringResource(R.string.debug_current_session) + " · " else "") +
                        stringResource(R.string.debug_lines, lines?.size ?: 0) + " · " + formatSize(file.length()),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onShare) { Icon(painterResource(R.drawable.ic_share), contentDescription = stringResource(R.string.common_share)) }
            IconButton(onClick = onSave) { Icon(painterResource(R.drawable.ic_save), contentDescription = stringResource(R.string.common_save_as)) }
            if (!isCurrent) IconButton(onClick = onDelete) { Icon(painterResource(R.drawable.ic_delete), contentDescription = stringResource(R.string.common_delete)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = onOpen) { Text(stringResource(R.string.debug_open_other)) }
            if (isCurrent) TextButton(onClick = { reload++ }) { Text(stringResource(R.string.common_refresh)) }
        }
        val content = lines
        if (content == null) {
            EmptyState(stringResource(R.string.common_loading))
            return@Column
        }
        SelectionContainer {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                itemsIndexed(content) { _, line ->
                    Text(
                        line.ifEmpty { " " },
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp,
                        color = when {
                            line.contains(" ERROR ") -> MaterialTheme.colorScheme.error
                            line.contains(" WARN ") -> MaterialTheme.colorScheme.tertiary
                            line.contains(" DEBUG ") -> MaterialTheme.colorScheme.onSurfaceVariant
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                    )
                }
                item { Gap(24) }
            }
        }
    }
}

private fun formatSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> String.format(java.util.Locale.ROOT, "%.1f MB", bytes / 1024.0 / 1024.0)
}

/** "Aktiv bis 19:42", "aktiv (dauerhaft)", "inaktiv …" – shared by this screen and the settings. */
@Composable
fun debugStatus(): String {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(5_000)
        }
    }
    val until = DebugPolicy.activeUntil(now)
    return when (DebugPolicy.reason(now)) {
        DebugPolicy.Reason.MANUAL -> stringResource(R.string.debug_status_manual)
        DebugPolicy.Reason.PERMANENT -> stringResource(R.string.debug_status_permanent)
        DebugPolicy.Reason.FIRST_DAY -> stringResource(R.string.debug_status_first_day, Dates.dateTime(until ?: now))
        DebugPolicy.Reason.AFTER_START -> stringResource(R.string.debug_status_after_start, Dates.dateTimeSeconds(until ?: now))
        DebugPolicy.Reason.NONE -> stringResource(R.string.debug_status_off)
    }
}
