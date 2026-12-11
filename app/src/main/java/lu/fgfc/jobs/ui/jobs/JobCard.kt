package lu.fgfc.jobs.ui.jobs

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import lu.fgfc.jobs.R
import lu.fgfc.jobs.data.db.JobWithDetail
import lu.fgfc.jobs.data.export.Dates
import lu.fgfc.jobs.domain.ChangeState
import lu.fgfc.jobs.domain.DeadlineKind
import lu.fgfc.jobs.domain.JobQuery
import lu.fgfc.jobs.ui.common.Gap

@Composable
fun JobCard(
    item: JobWithDetail,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** Set when the user already opened this offer ("Gesehen"). */
    seenAt: Long? = null
) {
    val job = item.job
    val state = ChangeState.fromName(job.lastChangeState)
    val deadlineKind = JobQuery.deadlineKindOf(item)

    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = when {
                seenAt != null -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.18f)
                state == ChangeState.NEW -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(Modifier.padding(14.dp)) {
            if (seenAt != null) {
                Text(
                    stringResource(R.string.seen_at, Dates.dateTime(seenAt)),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = seenGreen()
                )
                Gap(4)
            }
            Text(job.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Gap(6)
            Text(
                JobQuery.employerOf(item) + (job.region?.let { " · $it" } ?: ""),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            job.service?.let {
                Text(stringResource(R.string.fgfc_service) + ": $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Gap(8)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                job.normalizedCareerGroup?.let { Chip(JobQuery.displayGroup(it) ?: it) }
                job.applicationDeadline?.let {
                    Chip(
                        stringResource(R.string.card_deadline, it),
                        color = when (deadlineKind) {
                            DeadlineKind.SOON -> MaterialTheme.colorScheme.tertiary
                            DeadlineKind.PASSED -> MaterialTheme.colorScheme.error
                            else -> null
                        }
                    )
                }
                job.status?.let { Chip(it) }
                job.contractType?.let { Chip(it) }
                job.workload?.let { Chip(it) }
                job.vacancies?.let { Chip(stringResource(R.string.card_vacancies, it)) }
            }
            when (state) {
                ChangeState.NEW -> Note(stringResource(R.string.card_new_since, Dates.dateTime(job.firstSeenAt)), MaterialTheme.colorScheme.primary)
                ChangeState.CHANGED -> Note(stringResource(R.string.card_changed_at, Dates.dateTime(job.lastChangedAt)), MaterialTheme.colorScheme.tertiary)
                ChangeState.REAPPEARED -> Note(stringResource(R.string.card_reappeared, Dates.date(job.firstSeenAt)), MaterialTheme.colorScheme.tertiary)
                ChangeState.REMOVED -> Note(stringResource(R.string.card_removed_at, Dates.dateTime(job.lastChangedAt)), MaterialTheme.colorScheme.error)
                else -> Unit
            }
        }
    }
}

/** Green used for the "Gesehen" mark, readable in light and dark mode. */
@Composable
fun seenGreen(): Color = if (isSystemInDarkTheme()) Color(0xFF81C995) else Color(0xFF1E7B34)

@Composable
private fun Note(text: String, color: Color) {
    Gap(8)
    Text(text, style = MaterialTheme.typography.labelSmall, color = color)
}

/**
 * Purely visual tag. Deliberately not a (disabled) Material chip: those still swallow taps, so a
 * tap on a tag would not open the offer.
 */
@Composable
private fun Chip(label: String, color: Color? = null) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.padding(vertical = 3.dp)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = color ?: MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
        )
    }
}
