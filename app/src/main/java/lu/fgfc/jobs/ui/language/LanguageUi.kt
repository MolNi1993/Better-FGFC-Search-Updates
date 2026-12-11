package lu.fgfc.jobs.ui.language

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import lu.fgfc.jobs.R
import lu.fgfc.jobs.i18n.AppLanguage
import lu.fgfc.jobs.i18n.LanguageStore
import lu.fgfc.jobs.i18n.Languages
import lu.fgfc.jobs.ui.common.Gap
import lu.fgfc.jobs.ui.common.SectionCard

/** Shown once on the first start of the GitHub edition: pick the interface language. */
@Composable
fun LanguagePickerScreen(onChosen: (String) -> Unit) {
    val context = LocalContext.current
    var selected by rememberSaveable { mutableStateOf(LanguageStore.current(context)) }
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge)
            Gap(12)
            Text(stringResource(R.string.language_welcome_title), style = MaterialTheme.typography.headlineSmall)
            Gap(6)
            Text(
                stringResource(R.string.language_welcome_text),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Gap(12)
            Languages.ALL.forEach { language ->
                LanguageRow(language, selected == language.tag) { selected = language.tag }
            }
            Gap(16)
            Button(onClick = { onChosen(selected) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.language_continue))
            }
            Gap(24)
        }
    }
}

/** Settings section: current language and the list of all languages (collapsed by default). */
@Composable
fun LanguageSection(onChange: (String) -> Unit) {
    val context = LocalContext.current
    val current = LanguageStore.currentLanguage(context)
    var expanded by rememberSaveable { mutableStateOf(false) }
    SectionCard(stringResource(R.string.settings_language_title)) {
        Text(stringResource(R.string.settings_language_current, current.nativeName), style = MaterialTheme.typography.bodyLarge)
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                stringResource(R.string.settings_language_change),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f)
            )
            Text(
                if (expanded) stringResource(R.string.filter_collapse)
                else stringResource(R.string.filter_expand, Languages.ALL.size),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column {
                Languages.ALL.forEach { language ->
                    LanguageRow(language, language.tag == current.tag) {
                        if (language.tag != current.tag) onChange(language.tag)
                    }
                }
            }
        }
    }
}

@Composable
private fun LanguageRow(language: AppLanguage, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(language.nativeName, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp))
    }
}
