package dev.kosslan.mail.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

@Composable
internal fun FilterSettingsTopBar(onBack: () -> Unit) {
    SettingsTopBar(R.string.filters_title, onBack)
}

@Composable
internal fun LoadingFilters() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator()
    }
}

@Composable
internal fun FilterErrorCard(
    error: FilterSettingsError,
    onAction: (FilterSettingsAction) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(error.messageResource()),
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.error,
            )
            TextButton(onClick = { onAction(FilterSettingsAction.DismissError) }) {
                Text(stringResource(R.string.dismiss))
            }
        }
    }
}

@Composable
internal fun EditorModeSelector(useRawEditor: Boolean, onAction: (FilterSettingsAction) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = !useRawEditor,
            onClick = { onAction(FilterSettingsAction.EditorChanged(false)) },
            label = { Text(stringResource(R.string.filters_visual_editor)) },
        )
        FilterChip(
            selected = useRawEditor,
            onClick = { onAction(FilterSettingsAction.EditorChanged(true)) },
            label = { Text(stringResource(R.string.filters_raw_editor)) },
        )
    }
}

@Composable
internal fun VisualEditorHeader(onAdd: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.filters_rules),
            style = MaterialTheme.typography.titleMedium,
        )
        Button(onClick = onAdd) {
            Text(stringResource(R.string.filters_add_rule))
        }
    }
}

private fun FilterSettingsError.messageResource(): Int = when (this) {
    FilterSettingsError.LOAD -> R.string.filters_error_load
    FilterSettingsError.SAVE -> R.string.filters_error_save
    FilterSettingsError.VALIDATE -> R.string.filters_error_validate
    FilterSettingsError.VACATION -> R.string.vacation_error
}
