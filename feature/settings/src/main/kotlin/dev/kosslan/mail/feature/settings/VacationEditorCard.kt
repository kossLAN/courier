package dev.kosslan.mail.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.data.filter.VacationSettings

@Composable
internal fun VacationEditorCard(
    settings: VacationSettings,
    isSaving: Boolean,
    onChange: (VacationSettings) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.vacation_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(R.string.vacation_description),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            VacationEnabledSwitch(settings, onChange)
            VacationDateFields(settings, onChange)
            VacationMessageFields(settings, onChange)
            Button(onClick = onSave, enabled = !isSaving) {
                Text(
                    stringResource(
                        if (isSaving) R.string.vacation_saving else R.string.vacation_save,
                    ),
                )
            }
        }
    }
}

@Composable
private fun VacationEnabledSwitch(
    settings: VacationSettings,
    onChange: (VacationSettings) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Switch(
            checked = settings.isEnabled,
            onCheckedChange = { onChange(settings.copy(isEnabled = it)) },
        )
        Text(
            stringResource(
                if (settings.isEnabled) {
                    R.string.vacation_enabled
                } else {
                    R.string.vacation_disabled
                },
            ),
        )
    }
}

@Composable
private fun VacationMessageFields(
    settings: VacationSettings,
    onChange: (VacationSettings) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = settings.subject,
            onValueChange = { onChange(settings.copy(subject = it)) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.vacation_subject)) },
            singleLine = true,
        )
        OutlinedTextField(
            value = settings.textBody,
            onValueChange = { onChange(settings.copy(textBody = it)) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.vacation_message)) },
            minLines = VACATION_BODY_MIN_LINES,
        )
        OutlinedTextField(
            value = settings.htmlBody.orEmpty(),
            onValueChange = { value ->
                onChange(settings.copy(htmlBody = value.ifBlank { null }))
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.vacation_html_message)) },
            minLines = VACATION_HTML_MIN_LINES,
        )
    }
}

@Composable
private fun VacationDateFields(settings: VacationSettings, onChange: (VacationSettings) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = stringResource(R.string.vacation_date_hint),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        OutlinedTextField(
            value = settings.fromDate.orEmpty(),
            onValueChange = { value ->
                onChange(settings.copy(fromDate = value.ifBlank { null }))
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.vacation_from_date)) },
            placeholder = { Text(stringResource(R.string.vacation_date_example)) },
            singleLine = true,
        )
        OutlinedTextField(
            value = settings.toDate.orEmpty(),
            onValueChange = { value ->
                onChange(settings.copy(toDate = value.ifBlank { null }))
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.vacation_to_date)) },
            placeholder = { Text(stringResource(R.string.vacation_date_example)) },
            singleLine = true,
        )
    }
}

private const val VACATION_BODY_MIN_LINES = 4
private const val VACATION_HTML_MIN_LINES = 3
