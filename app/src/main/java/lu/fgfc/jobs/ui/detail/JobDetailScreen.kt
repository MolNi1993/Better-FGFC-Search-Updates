package lu.fgfc.jobs.ui.detail

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import kotlinx.coroutines.launch
import lu.fgfc.jobs.ui.jobs.seenGreen
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import lu.fgfc.jobs.AppContainer
import lu.fgfc.jobs.R
import lu.fgfc.jobs.data.MapJson
import lu.fgfc.jobs.data.export.Dates
import lu.fgfc.jobs.data.parser.FgfcSelectors
import lu.fgfc.jobs.data.parser.LinkKind
import lu.fgfc.jobs.data.parser.UrlNormalizer
import lu.fgfc.jobs.debug.DebugLog
import lu.fgfc.jobs.domain.ChangeState
import lu.fgfc.jobs.domain.JobQuery
import lu.fgfc.jobs.ui.common.EmptyState
import lu.fgfc.jobs.ui.common.Gap
import lu.fgfc.jobs.ui.common.LabeledValue
import lu.fgfc.jobs.ui.common.SectionCard

@Composable
fun JobDetailScreen(
    container: AppContainer,
    identityKey: String,
    onBack: () -> Unit
) {
    val flow = remember(identityKey) { container.repository.observeJob(identityKey) }
    val seenFlow = remember { container.repository.observeSeen() }
    val seen by seenFlow.collectAsState(initial = emptyMap())
    val scope = rememberCoroutineScope()
    val item by flow.collectAsState(initial = null)
    val context = LocalContext.current

    fun open(url: String, what: String) {
        DebugLog.ui("$what öffnen: $url")
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            .onFailure { DebugLog.w("UI", "Link konnte nicht geöffnet werden: $url", it) }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        Gap(8)
        IconButton(onClick = onBack) {
            Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.common_back))
        }

        val current = item
        if (current == null) {
            EmptyState(stringResource(R.string.detail_missing))
            return@Column
        }

        val job = current.job
        val detail = current.detail
        val state = ChangeState.fromName(job.lastChangeState)
        val kind = UrlNormalizer.kindOf(job.linkUrl)

        Text(job.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Gap(4)
        Text(JobQuery.employerOf(current), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Gap(6)
        Text(
            when (state) {
                ChangeState.NEW -> stringResource(R.string.card_new_since, Dates.dateTime(job.firstSeenAt))
                ChangeState.CHANGED -> stringResource(R.string.detail_changed, Dates.dateTime(job.lastChangedAt))
                ChangeState.REAPPEARED -> stringResource(R.string.detail_reappeared, Dates.dateTime(job.lastChangedAt))
                ChangeState.REMOVED -> stringResource(R.string.detail_removed, Dates.dateTime(job.lastChangedAt))
                else -> stringResource(R.string.detail_first_seen, Dates.dateTime(job.firstSeenAt))
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary
        )

        Gap(14)
        val link = job.linkUrl
        if (link != null) {
            Button(onClick = { open(link, "Ausschreibung") }, modifier = Modifier.fillMaxWidth()) {
                Icon(painterResource(R.drawable.ic_open_external), contentDescription = null)
                Text(
                    when (kind) {
                        LinkKind.PDF -> "  " + stringResource(R.string.detail_open_pdf)
                        LinkKind.SKEELED -> "  " + stringResource(R.string.detail_open_skeeled)
                        else -> "  " + stringResource(R.string.detail_open)
                    }
                )
            }
        }
        Gap(6)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val apply = job.applyUrl
            if (apply != null && apply != link) {
                OutlinedButton(onClick = { open(apply, "Bewerbungslink") }) { Text(stringResource(R.string.fgfc_apply)) }
            }
            OutlinedButton(onClick = { open(FgfcSelectors.START_URL, "FGFC-Stellenbörse") }) { Text(stringResource(R.string.detail_view_fgfc)) }
        }
        val seenAt = seen[job.identityKey]?.takeIf { JobQuery.isSeen(current, seen) }
        Gap(4)
        if (seenAt != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.seen_at, Dates.dateTime(seenAt)),
                    style = MaterialTheme.typography.labelLarge,
                    color = seenGreen(),
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = {
                    DebugLog.ui("Als ungesehen markiert: ${job.identityKey}")
                    scope.launch { container.repository.markUnseen(job.identityKey) }
                }) { Text(stringResource(R.string.detail_mark_unseen)) }
            }
        } else {
            TextButton(onClick = {
                DebugLog.ui("Als gesehen markiert (Detail): ${job.identityKey}")
                scope.launch { container.repository.markSeen(job.identityKey) }
            }) { Text(stringResource(R.string.detail_mark_seen)) }
        }

        Gap(16)
        SectionCard(stringResource(R.string.detail_section_fgfc)) {
            LabeledValue(stringResource(R.string.fgfc_employer), JobQuery.prettyEmployer(job.employer))
            LabeledValue(stringResource(R.string.fgfc_region), job.region)
            LabeledValue(stringResource(R.string.fgfc_sector), job.sector)
            LabeledValue(stringResource(R.string.fgfc_service), job.service)
            LabeledValue(stringResource(R.string.fgfc_status), job.status)
            LabeledValue(stringResource(R.string.fgfc_workload), job.workload)
            LabeledValue(stringResource(R.string.fgfc_contract), job.contractType)
            LabeledValue(stringResource(R.string.fgfc_vacancies), job.vacancies)
            LabeledValue(stringResource(R.string.fgfc_deadline), job.applicationDeadline)
        }

        Gap(12)
        SectionCard(stringResource(R.string.detail_section_group)) {
            LabeledValue(
                stringResource(R.string.fgfc_career_group) + " " + stringResource(R.string.detail_group_original),
                job.careerGroupRaw ?: stringResource(R.string.detail_not_given)
            )
            LabeledValue(stringResource(R.string.detail_group_normalized), JobQuery.displayGroup(job.normalizedCareerGroup))
        }

        val extras = MapJson.decode(job.extraFieldsJson)
        if (extras.isNotEmpty()) {
            Gap(12)
            SectionCard(stringResource(R.string.detail_section_more)) {
                extras.forEach { (k, v) -> LabeledValue(k, v) }
            }
        }

        Gap(12)
        if (detail != null) {
            SectionCard(stringResource(R.string.detail_section_employer_loaded, Dates.dateTime(detail.fetchedAt))) {
                LabeledValue(stringResource(R.string.detail_page_title), detail.pageTitle)
                detail.note?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Gap(6)
                }
                LabeledValue(stringResource(R.string.detail_email), detail.contactEmail)
                LabeledValue(stringResource(R.string.detail_phone), detail.contactPhone)
                detail.description?.let {
                    Gap(6)
                    SelectionContainer { Text(it, style = MaterialTheme.typography.bodyMedium) }
                }
            }
        } else {
            SectionCard(stringResource(R.string.detail_section_employer)) {
                Text(
                    stringResource(R.string.detail_not_loaded),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Gap(12)
        SectionCard(stringResource(R.string.detail_section_tech)) {
            LabeledValue("Identity-Key", job.identityKey)
            LabeledValue(stringResource(R.string.detail_link_published), job.linkUrl ?: "—")
            LabeledValue(stringResource(R.string.detail_link_kind), stringResource(kind.labelRes))
            LabeledValue(stringResource(R.string.detail_canonical_url), job.canonicalUrl)
            LabeledValue("Content-Hash (SHA-256)", job.contentHash)
            LabeledValue(stringResource(R.string.detail_last_seen), Dates.dateTime(job.lastSeenAt))
            LabeledValue(stringResource(R.string.detail_last_state), state.name)
        }
        Gap(28)
    }
}
