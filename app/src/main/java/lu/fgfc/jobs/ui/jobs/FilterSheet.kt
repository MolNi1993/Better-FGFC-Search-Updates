package lu.fgfc.jobs.ui.jobs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import lu.fgfc.jobs.R
import lu.fgfc.jobs.domain.DeadlineKind
import lu.fgfc.jobs.domain.FilterOptions
import lu.fgfc.jobs.domain.JobFilter
import lu.fgfc.jobs.domain.JobQuery
import lu.fgfc.jobs.domain.WorkloadKind
import lu.fgfc.jobs.ui.common.Gap

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterSheet(
    filter: JobFilter,
    options: FilterOptions,
    onChange: (JobFilter) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 680.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.filter_title), style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = onClear) { Text(stringResource(R.string.filter_clear_all)) }
            }
            Text(
                stringResource(R.string.filter_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Gap(12)

            val deadlineLabels = DeadlineKind.entries.associate { it.name to stringResource(it.labelRes) }
            val workloadLabels = WorkloadKind.entries.associate { it.name to stringResource(it.labelRes) }
            ChipGroup(
                title = stringResource(R.string.sort_career_group),
                initiallyExpanded = true,
                values = options.careerGroups,
                selected = filter.careerGroups,
                label = { JobQuery.displayGroup(it) ?: it },
                onToggle = { onChange(filter.copy(careerGroups = filter.careerGroups.toggle(it))) }
            )
            ChipGroup(
                title = stringResource(R.string.fgfc_region),
                values = options.regions,
                selected = filter.regions,
                onToggle = { onChange(filter.copy(regions = filter.regions.toggle(it))) }
            )
            ChipGroup(
                title = stringResource(R.string.sort_deadline),
                values = DeadlineKind.entries.map { it.name },
                selected = filter.deadlineKinds.map { it.name }.toSet(),
                label = { deadlineLabels[it] ?: it },
                onToggle = { name ->
                    val kind = DeadlineKind.valueOf(name)
                    onChange(filter.copy(deadlineKinds = filter.deadlineKinds.toggle(kind)))
                }
            )
            ChipGroup(
                title = stringResource(R.string.filter_workload),
                values = WorkloadKind.entries.map { it.name },
                selected = filter.workloadKinds.map { it.name }.toSet(),
                label = { workloadLabels[it] ?: it },
                onToggle = { name ->
                    val kind = WorkloadKind.valueOf(name)
                    onChange(filter.copy(workloadKinds = filter.workloadKinds.toggle(kind)))
                }
            )
            ChipGroup(
                title = stringResource(R.string.fgfc_status),
                values = options.statuses,
                selected = filter.statuses,
                onToggle = { onChange(filter.copy(statuses = filter.statuses.toggle(it))) }
            )
            ChipGroup(
                title = stringResource(R.string.fgfc_contract),
                values = options.contractTypes,
                selected = filter.contractTypes,
                onToggle = { onChange(filter.copy(contractTypes = filter.contractTypes.toggle(it))) }
            )
            ChipGroup(
                title = stringResource(R.string.fgfc_sector),
                values = options.sectors,
                selected = filter.sectors,
                onToggle = { onChange(filter.copy(sectors = filter.sectors.toggle(it))) }
            )
            ChipGroup(
                title = stringResource(R.string.filter_employer),
                values = options.employers,
                selected = filter.employers,
                label = { JobQuery.prettyEmployer(it) ?: it },
                onToggle = { onChange(filter.copy(employers = filter.employers.toggle(it))) }
            )
            ChipGroup(
                title = stringResource(R.string.fgfc_service),
                values = options.services,
                selected = filter.services,
                onToggle = { onChange(filter.copy(services = filter.services.toggle(it))) }
            )
        }
    }
}

/**
 * A filter group with a tappable header. Only "Laufbahn-/Gehaltsgruppe" starts expanded; all
 * others start collapsed and show how many values are selected.
 */
@Composable
private fun ChipGroup(
    title: String,
    values: List<String>,
    selected: Set<String>,
    onToggle: (String) -> Unit,
    label: (String) -> String = { it },
    initiallyExpanded: Boolean = false
) {
    if (values.isEmpty()) return
    var expanded by rememberSaveable(title) { mutableStateOf(initiallyExpanded) }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        if (selected.isNotEmpty()) {
            Text(
                stringResource(R.string.filter_selected, selected.size) + "  ",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Text(
            if (expanded) stringResource(R.string.filter_collapse) else stringResource(R.string.filter_expand, values.size),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    AnimatedVisibility(visible = expanded) {
        Column {
            Gap(2)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                values.forEach { value ->
                    FilterChip(
                        selected = value in selected,
                        onClick = { onToggle(value) },
                        label = { Text(label(value), style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
            Gap(6)
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
}

private fun <T> Set<T>.toggle(value: T): Set<T> =
    if (value in this) this - value else this + value
