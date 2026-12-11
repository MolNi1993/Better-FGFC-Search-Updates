package lu.fgfc.jobs.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.work.WorkInfo
import lu.fgfc.jobs.R
import lu.fgfc.jobs.data.export.Dates
import lu.fgfc.jobs.domain.JobTab
import lu.fgfc.jobs.domain.ScanStatus
import lu.fgfc.jobs.domain.ScanUiState
import lu.fgfc.jobs.ui.common.Gap
import lu.fgfc.jobs.ui.common.ScanProgressView
import lu.fgfc.jobs.ui.common.SectionCard
import lu.fgfc.jobs.ui.common.StatTile

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenTab: (JobTab) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDebugLog: () -> Unit,
    onResetInputs: () -> Unit,
    onExit: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    val lastScan = state.lastSuccessfulScan
    val scanning = state.scanState is ScanUiState.Running

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(
            stringResource(R.string.home_intro),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Gap(14)

        SectionCard(stringResource(R.string.home_last_scan)) {
            Text(
                lastScan?.finishedAt?.let { Dates.dateTime(it) } ?: stringResource(R.string.home_no_scan_yet),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            if (lastScan != null) {
                Text(
                    stringResource(R.string.home_last_scan_info, lastScan.jobsParsed, triggerLabel(lastScan.trigger)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Gap(14)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile(value = state.activeJobs.toString(), label = stringResource(R.string.stat_active), modifier = Modifier.weight(1f))
                StatTile(
                    value = (lastScan?.newCount ?: 0).toString(),
                    label = stringResource(R.string.stat_new),
                    modifier = Modifier.weight(1f),
                    emphasise = (lastScan?.newCount ?: 0) > 0
                )
                StatTile(value = (lastScan?.changedCount ?: 0).toString(), label = stringResource(R.string.stat_changed), modifier = Modifier.weight(1f))
                StatTile(value = (lastScan?.removedCount ?: 0).toString(), label = stringResource(R.string.stat_removed), modifier = Modifier.weight(1f))
            }
            if ((lastScan?.reappearedCount ?: 0) > 0) {
                Gap(8)
                Text(stringResource(R.string.home_reappeared, lastScan?.reappearedCount ?: 0), style = MaterialTheme.typography.bodySmall)
            }
            if ((lastScan?.newCount ?: 0) > 0) {
                Gap(4)
                TextButton(onClick = { onOpenTab(JobTab.NEW) }) { Text(stringResource(R.string.home_show_new)) }
            }
        }

        Gap(16)
        if (scanning) {
            OutlinedButton(
                onClick = viewModel::cancelScan,
                modifier = Modifier.fillMaxWidth().height(56.dp)
            ) { Text(stringResource(R.string.home_scan_running_cancel), style = MaterialTheme.typography.titleMedium) }
        } else {
            Button(
                onClick = viewModel::scanNow,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                colors = ButtonDefaults.buttonColors()
            ) {
                Icon(painterResource(R.drawable.ic_refresh), contentDescription = null)
                Text("  " + stringResource(R.string.home_scan_now), style = MaterialTheme.typography.titleMedium)
            }
        }

        val offline = state.offlineNotice
        if (offline != null) {
            Gap(14)
            SectionCard {
                Text(offline, style = MaterialTheme.typography.bodyMedium)
                Gap(6)
                TextButton(onClick = viewModel::dismissOffline) { Text(stringResource(R.string.common_ok)) }
            }
        }

        when (val scanState = state.scanState) {
            is ScanUiState.Running -> {
                Gap(16)
                ScanProgressView(scanState.progress)
                Gap(6)
                Text(
                    stringResource(R.string.progress_leave_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            is ScanUiState.Finished -> {
                Gap(16)
                val s = scanState.summary
                SectionCard(
                    when (s.status) {
                        ScanStatus.SUCCESS -> stringResource(if (s.isBaseline) R.string.result_baseline_done else R.string.result_scan_done)
                        ScanStatus.INCOMPLETE -> stringResource(R.string.result_incomplete)
                        else -> stringResource(R.string.result_failed)
                    }
                ) {
                    if (s.status == ScanStatus.SUCCESS) {
                        if (s.isBaseline) {
                            Text(stringResource(R.string.result_baseline_created), style = MaterialTheme.typography.bodyLarge)
                            Gap(6)
                            Text(
                                stringResource(R.string.result_baseline_text, s.jobsParsed),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Text(
                                stringResource(R.string.result_counts, s.newCount, s.changedCount, s.reappearedCount, s.removedCount),
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Gap(6)
                            Text(
                                stringResource(R.string.result_details, s.jobsParsed, s.detailsFetched, s.unchangedCount),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        Text(s.errorMessage ?: stringResource(R.string.result_unknown_error), style = MaterialTheme.typography.bodyMedium)
                    }
                    if (s.warnings.isNotEmpty()) {
                        Gap(8)
                        Text(
                            stringResource(R.string.result_warnings, s.warnings.size),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Gap(8)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (s.status == ScanStatus.SUCCESS && s.newCount > 0) {
                            TextButton(onClick = { onOpenTab(JobTab.NEW) }) { Text(stringResource(R.string.home_show_new)) }
                        }
                        TextButton(onClick = viewModel::dismissResult) { Text(stringResource(R.string.common_hide)) }
                    }
                }
            }

            ScanUiState.Idle -> Unit
        }

        Gap(16)
        SectionCard(stringResource(R.string.section_background)) {
            val s = state.settings
            if (s.backgroundScan) {
                Text(stringResource(R.string.home_background_on, s.backgroundIntervalHours), style = MaterialTheme.typography.bodyMedium)
                val work = state.backgroundWork
                val next = work?.nextScheduleTimeMillis?.takeIf { it > 0 && it != Long.MAX_VALUE }
                Text(
                    when {
                        work == null -> stringResource(R.string.home_background_planning)
                        work.state == WorkInfo.State.RUNNING -> stringResource(R.string.home_background_running)
                        next != null -> stringResource(R.string.home_background_next, Dates.dateTime(next))
                        else -> stringResource(R.string.home_background_status, work.state.name)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(stringResource(R.string.home_background_off), style = MaterialTheme.typography.bodyMedium)
            }
            Gap(4)
            TextButton(onClick = onOpenSettings) { Text(stringResource(R.string.home_background_settings)) }
        }

        Gap(12)
        SectionCard(stringResource(R.string.home_note_title)) {
            Text(
                stringResource(R.string.home_note_text),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Gap(16)
        OutlinedButton(onClick = onResetInputs, modifier = Modifier.fillMaxWidth()) {
            Icon(painterResource(R.drawable.ic_reset), contentDescription = null)
            Text("  " + stringResource(R.string.reset_inputs))
        }
        Gap(8)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onOpenDebugLog, modifier = Modifier.weight(1f)) {
                Icon(painterResource(R.drawable.ic_bug), contentDescription = null)
                Text("  " + stringResource(R.string.home_debug))
            }
            Button(
                onClick = onExit,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Icon(painterResource(R.drawable.ic_power), contentDescription = null)
                Text("  " + stringResource(R.string.exit_app))
            }
        }
        Gap(24)
    }
}

@Composable
fun triggerLabel(trigger: String): String = when (trigger) {
    "MANUAL" -> stringResource(R.string.trigger_manual)
    "AUTO_ON_OPEN" -> stringResource(R.string.trigger_on_open)
    "BACKGROUND" -> stringResource(R.string.trigger_background)
    else -> trigger
}
