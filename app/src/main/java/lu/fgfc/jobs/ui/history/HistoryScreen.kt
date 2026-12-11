package lu.fgfc.jobs.ui.history

import androidx.compose.ui.res.stringResource
import lu.fgfc.jobs.R
import lu.fgfc.jobs.ui.home.triggerLabel

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import lu.fgfc.jobs.AppContainer
import lu.fgfc.jobs.data.export.Dates
import lu.fgfc.jobs.domain.ScanStatus
import lu.fgfc.jobs.ui.common.EmptyState
import lu.fgfc.jobs.ui.common.Gap

@Composable
fun HistoryScreen(
    container: AppContainer,
    onOpenLogs: (Long) -> Unit
) {
    val flow = remember { container.repository.observeRecentScans() }
    val scans by flow.collectAsState(initial = emptyList())

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Gap(16)
        Text(stringResource(R.string.history_title), style = MaterialTheme.typography.headlineSmall)
        Text(
            stringResource(R.string.history_text),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Gap(12)
        if (scans.isEmpty()) {
            EmptyState(stringResource(R.string.history_empty))
            return@Column
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(scans, key = { it.scanId }) { scan ->
                val status = runCatching { ScanStatus.valueOf(scan.status) }.getOrNull()
                Card(
                    onClick = { onOpenLogs(scan.scanId) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = when (status) {
                            ScanStatus.SUCCESS -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            ScanStatus.INCOMPLETE -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.4f)
                            else -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
                        }
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text(
                            Dates.dateTime(scan.finishedAt ?: scan.startedAt),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Gap(4)
                        when (status) {
                            ScanStatus.SUCCESS -> Text(
                                stringResource(R.string.history_success, scan.jobsParsed, scan.newCount, scan.changedCount, scan.removedCount) +
                                    if (scan.reappearedCount > 0) " – " + stringResource(R.string.history_reappeared, scan.reappearedCount) else "",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            ScanStatus.INCOMPLETE -> Text(
                                stringResource(R.string.history_incomplete),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            ScanStatus.RUNNING -> Text(stringResource(R.string.history_running), style = MaterialTheme.typography.bodyMedium)
                            else -> Text(stringResource(R.string.history_failed), style = MaterialTheme.typography.bodyMedium)
                        }
                        if (scan.isBaseline) {
                            Gap(2)
                            Text(stringResource(R.string.history_baseline), style = MaterialTheme.typography.labelSmall)
                        }
                        scan.errorMessage?.let {
                            Gap(4)
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                        Gap(6)
                        Text(
                            stringResource(R.string.history_footer, scan.scanId, scan.pagesLoaded, triggerLabel(scan.trigger)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            item { Gap(20) }
        }
    }
}
