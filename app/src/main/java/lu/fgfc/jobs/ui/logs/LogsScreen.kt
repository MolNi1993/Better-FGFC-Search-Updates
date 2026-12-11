package lu.fgfc.jobs.ui.logs

import androidx.compose.ui.res.stringResource
import lu.fgfc.jobs.BuildConfig
import lu.fgfc.jobs.i18n.L10n

import android.content.Intent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import lu.fgfc.jobs.AppContainer
import lu.fgfc.jobs.R
import lu.fgfc.jobs.data.export.Dates
import lu.fgfc.jobs.data.export.ExportManager
import lu.fgfc.jobs.data.export.ExportResult
import lu.fgfc.jobs.ui.common.EmptyState
import lu.fgfc.jobs.ui.common.Gap

@Composable
fun LogsScreen(
    container: AppContainer,
    scanId: Long,
    onBack: () -> Unit
) {
    val flow = remember(scanId) { container.repository.observeLogs(scanId) }
    val logs by flow.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    fun exportLog(share: Boolean) {
        scope.launch {
            val entries = container.repository.logsFor(scanId)
            val scan = container.repository.scanById(scanId)
            val text = buildString {
                appendLine(L10n.get(R.string.logs_export_title, BuildConfig.APP_NAME))
                appendLine("Scan-ID: $scanId")
                scan?.let {
                    appendLine(L10n.get(R.string.logs_export_start, Dates.dateTimeSeconds(it.startedAt)))
                    it.finishedAt?.let { f -> appendLine(L10n.get(R.string.logs_export_end, Dates.dateTimeSeconds(f))) }
                    appendLine(L10n.get(R.string.logs_export_status, it.status, it.trigger))
                    appendLine(L10n.get(R.string.logs_export_pages, it.pagesLoaded, it.jobsParsed))
                    appendLine(
                        L10n.get(
                            R.string.logs_export_counts, it.newCount, it.changedCount, it.reappearedCount,
                            it.removedCount, it.unchangedCount
                        )
                    )
                    it.errorMessage?.let { m -> appendLine(L10n.get(R.string.logs_export_error, m)) }
                }
                appendLine()
                appendLine("-".repeat(70))
                entries.forEach {
                    appendLine("${Dates.dateTimeSeconds(it.timestamp)}  ${it.level.padEnd(5)}  ${it.message}")
                }
            }
            val result = container.exportManager.writeText(
                ExportManager.fileName(L10n.get(R.string.file_kind_scan_log) + "_Scan$scanId", System.currentTimeMillis(), "txt"),
                text
            )
            if (result is ExportResult.Success && share) {
                val intent = container.exportManager.shareIntent(result.uri, "text/plain", L10n.get(R.string.logs_export_title, BuildConfig.APP_NAME))
                runCatching { context.startActivity(Intent.createChooser(intent, context.getString(R.string.logs_share))) }
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.common_back)) }
            Text(stringResource(R.string.logs_title, scanId), style = MaterialTheme.typography.titleMedium)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = { exportLog(share = false) }) { Text(stringResource(R.string.logs_save_txt)) }
            TextButton(onClick = { exportLog(share = true) }) { Text(stringResource(R.string.common_share)) }
        }
        Gap(4)
        if (logs.isEmpty()) {
            EmptyState(stringResource(R.string.logs_empty))
            return@Column
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(logs, key = { it.id }) { entry ->
                Column(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Text(
                        "${Dates.dateTimeSeconds(entry.timestamp)}  ${entry.level}",
                        style = MaterialTheme.typography.labelSmall,
                        color = when (entry.level) {
                            "ERROR" -> MaterialTheme.colorScheme.error
                            "WARN" -> MaterialTheme.colorScheme.tertiary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        Text(
                            entry.message,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
            item { Gap(24) }
        }
    }
}
