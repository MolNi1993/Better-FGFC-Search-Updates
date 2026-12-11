package lu.fgfc.jobs.ui.jobs

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import lu.fgfc.jobs.R
import lu.fgfc.jobs.domain.JobSort
import lu.fgfc.jobs.domain.JobTab
import lu.fgfc.jobs.ui.common.EmptyState
import lu.fgfc.jobs.ui.common.Gap

@Composable
fun JobsScreen(
    viewModel: JobsViewModel,
    snackbarHostState: SnackbarHostState,
    onOpenJob: (String) -> Unit
) {
    val state by viewModel.state.collectAsState()
    val exporting by viewModel.exporting.collectAsState()
    val feedback by viewModel.exportFeedback.collectAsState()
    val context = LocalContext.current

    var showFilters by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showExportMenu by remember { mutableStateOf(false) }

    LaunchedEffect(feedback) {
        val current = feedback ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = current.message,
            actionLabel = if (current.uri != null) context.getString(R.string.common_share) else null,
            withDismissAction = true
        )
        if (result == SnackbarResult.ActionPerformed) {
            viewModel.shareIntentFor(current)?.let { intent ->
                runCatching { context.startActivity(Intent.createChooser(intent, context.getString(R.string.export_share_title))) }
            }
        }
        viewModel.dismissExportFeedback()
    }

    Column(Modifier.fillMaxSize()) {
        PrimaryScrollableTabRow(
            selectedTabIndex = JobTab.entries.indexOf(state.tab),
            edgePadding = 8.dp
        ) {
            JobTab.entries.forEach { tab ->
                val count = state.counts[tab] ?: 0
                Tab(
                    selected = state.tab == tab,
                    onClick = { viewModel.selectTab(tab) },
                    text = {
                        val label = stringResource(tab.labelRes)
                        if (count > 0 && tab != JobTab.ALL) {
                            BadgedBox(badge = { Badge { Text(count.toString()) } }) { Text(label) }
                        } else {
                            Text(if (tab == JobTab.ALL) "$label ($count)" else label)
                        }
                    }
                )
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::updateQuery,
                modifier = Modifier.weight(1f),
                singleLine = true,
                label = { Text(stringResource(R.string.jobs_search)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.updateQuery("") }) {
                            Icon(painterResource(R.drawable.ic_clear), contentDescription = stringResource(R.string.jobs_search_clear))
                        }
                    }
                }
            )
            IconButton(onClick = { showFilters = true }) {
                if (state.filter.activeCount > 0) {
                    BadgedBox(badge = { Badge { Text(state.filter.activeCount.toString()) } }) {
                        Icon(painterResource(R.drawable.ic_filter), contentDescription = stringResource(R.string.filter_title))
                    }
                } else {
                    Icon(painterResource(R.drawable.ic_filter), contentDescription = stringResource(R.string.filter_title))
                }
            }
            if (state.hasCustomInputs) {
                IconButton(onClick = viewModel::resetInputs) {
                    Icon(painterResource(R.drawable.ic_reset), contentDescription = stringResource(R.string.reset_inputs))
                }
            }
            Box2 {
                IconButton(onClick = { showSortMenu = true }) {
                    Icon(painterResource(R.drawable.ic_sort), contentDescription = stringResource(R.string.jobs_sort))
                }
                DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                    Text(
                        "  " + stringResource(R.string.jobs_sort_by),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(8.dp)
                    )
                    JobSort.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(stringResource(option.labelRes) + if (state.sort == option) "  ✓" else "") },
                            onClick = {
                                viewModel.selectSort(option)
                                showSortMenu = false
                            }
                        )
                    }
                }
            }
            Box2 {
                IconButton(onClick = { showExportMenu = true }, enabled = !exporting) {
                    Icon(painterResource(R.drawable.ic_share), contentDescription = stringResource(R.string.jobs_export))
                }
                DropdownMenu(expanded = showExportMenu, onDismissRequest = { showExportMenu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.export_txt_compact)) },
                        onClick = { showExportMenu = false; viewModel.exportTxt(detailed = false) }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.export_txt_detailed)) },
                        onClick = { showExportMenu = false; viewModel.exportTxt(detailed = true) }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.export_pdf_compact)) },
                        onClick = { showExportMenu = false; viewModel.exportPdf(detailed = false) }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.export_pdf_detailed)) },
                        onClick = { showExportMenu = false; viewModel.exportPdf(detailed = true) }
                    )
                }
            }
        }

        if (exporting) LinearProgressIndicator(Modifier.fillMaxWidth())

        if (state.jobs.isEmpty()) {
            EmptyState(
                when {
                    state.query.isNotEmpty() || state.filter.activeCount > 0 ->
                        stringResource(R.string.jobs_empty_filtered)
                    state.tab == JobTab.ALL -> stringResource(R.string.jobs_empty_all)
                    else -> stringResource(R.string.jobs_empty_tab)
                }
            )
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 12.dp, end = 12.dp, top = 4.dp, bottom = 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    val seenCount = state.jobs.count { state.isSeen(it) }
                    Text(
                        stringResource(R.string.jobs_count, state.jobs.size, stringResource(state.sort.labelRes)) +
                            if (seenCount > 0) " · " + stringResource(R.string.jobs_seen_count, seenCount) else "",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                items(state.jobs, key = { it.job.identityKey }) { item ->
                    JobCard(
                        item = item,
                        seenAt = if (state.isSeen(item)) state.seen[item.job.identityKey] else null,
                        onClick = { onOpenJob(item.job.identityKey) },
                        modifier = Modifier.animateItem()
                    )
                }
                item { Gap(8) }
            }
        }
    }

    if (showFilters) {
        FilterSheet(
            filter = state.filter,
            options = state.options,
            onChange = viewModel::updateFilter,
            onClear = viewModel::clearFilter,
            onDismiss = { showFilters = false }
        )
    }
}

/** Tiny wrapper so a DropdownMenu can be anchored to its IconButton. */
@Composable
private fun Box2(content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.Box { content() }
}
