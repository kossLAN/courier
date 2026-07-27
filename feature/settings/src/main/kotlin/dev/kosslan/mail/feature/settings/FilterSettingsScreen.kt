package dev.kosslan.mail.feature.settings

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.data.filter.FilterAction
import dev.kosslan.mail.core.data.filter.FilterActionType
import dev.kosslan.mail.core.data.filter.FilterComparator
import dev.kosslan.mail.core.data.filter.FilterCondition
import dev.kosslan.mail.core.data.filter.FilterConditionField
import dev.kosslan.mail.core.data.filter.FilterRule
import dev.kosslan.mail.core.data.filter.FilterValidation
import dev.kosslan.mail.core.data.filter.VacationSettings
import dev.kosslan.mail.core.ui.MailTheme

@Composable
internal fun FilterSettingsScreen(
    state: FilterSettingsUiState,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onAction: (FilterSettingsAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = { FilterSettingsTopBar(onBack) },
    ) { padding ->
        FilterSettingsList(
            state = state,
            onAction = onAction,
            modifier = Modifier.padding(padding),
        )
    }
}

@Composable
private fun FilterSettingsList(
    state: FilterSettingsUiState,
    onAction: (FilterSettingsAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
    ) {
        if (state.isLoading) {
            item { LoadingFilters() }
        } else {
            stateItems(state, onAction)
        }
    }
}

private fun LazyListScope.stateItems(
    state: FilterSettingsUiState,
    onAction: (FilterSettingsAction) -> Unit,
) {
    state.error?.let { error ->
        item { FilterErrorCard(error, onAction) }
    }
    sieveItems(state, onAction)
    if (state.vacationSupported) {
        item { HorizontalDivider() }
        item {
            VacationEditorCard(
                settings = state.vacation,
                isSaving = state.isVacationSaving,
                onChange = { onAction(FilterSettingsAction.VacationChanged(it)) },
                onSave = { onAction(FilterSettingsAction.SaveVacation) },
            )
        }
    }
}

private fun LazyListScope.sieveItems(
    state: FilterSettingsUiState,
    onAction: (FilterSettingsAction) -> Unit,
) {
    if (!state.isSupported) {
        item {
            Text(
                text = stringResource(R.string.filters_unsupported),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    item { EditorModeSelector(state.useRawEditor, onAction) }
    state.capabilities?.let { capabilities ->
        item {
            Text(
                text = stringResource(R.string.filters_server, capabilities.implementation),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (state.useRawEditor) {
        item { RawScriptEditor(state, onAction) }
    } else {
        visualRuleItems(state, onAction)
    }
    item { FilterSaveActions(state = state, onAction = onAction) }
}

private fun LazyListScope.visualRuleItems(
    state: FilterSettingsUiState,
    onAction: (FilterSettingsAction) -> Unit,
) {
    item {
        VisualEditorHeader(onAdd = { onAction(FilterSettingsAction.AddRule) })
    }
    val managed = state.rules.filterNot(FilterRule::isReadOnly)
    items(state.rules, key = FilterRule::id) { rule ->
        val position = managed.indexOfFirst { it.id == rule.id }
        FilterRuleCard(
            rule = rule,
            canMoveUp = position > 0,
            canMoveDown = position >= 0 && position < managed.lastIndex,
            onChange = { onAction(FilterSettingsAction.UpdateRule(it)) },
            onDelete = { onAction(FilterSettingsAction.DeleteRule(rule.id)) },
            onMove = { onAction(FilterSettingsAction.MoveRule(rule.id, it)) },
        )
    }
}

@Composable
private fun RawScriptEditor(
    state: FilterSettingsUiState,
    onAction: (FilterSettingsAction) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.filters_raw_warning),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = state.rawScript,
            onValueChange = {
                onAction(FilterSettingsAction.RawScriptChanged(it))
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.filters_script)) },
            minLines = RAW_EDITOR_MIN_LINES,
            textStyle = MaterialTheme.typography.bodySmall,
        )
        ValidationStatus(state.validation)
    }
}

@Composable
private fun ValidationStatus(validation: FilterValidation?) {
    if (validation == null) return
    Text(
        text =
            if (validation.isValid) {
                stringResource(R.string.filters_valid)
            } else {
                validation.errors.joinToString("\n")
            },
        color =
            if (validation.isValid) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.error
            },
    )
}

@Composable
private fun FilterSaveActions(
    state: FilterSettingsUiState,
    onAction: (FilterSettingsAction) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state.useRawEditor) {
            TextButton(onClick = { onAction(FilterSettingsAction.ValidateRaw) }) {
                Text(stringResource(R.string.filters_validate))
            }
        }
        Button(
            onClick = { onAction(FilterSettingsAction.SaveFilters) },
            enabled = !state.isSaving,
        ) {
            Text(
                stringResource(
                    if (state.isSaving) R.string.filters_saving else R.string.filters_save,
                ),
            )
        }
    }
}

@Preview(name = "Filters light", showBackground = true)
@Preview(
    name = "Filters dark",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun FilterSettingsScreenPreview() {
    MailTheme {
        FilterSettingsScreen(
            state =
                FilterSettingsUiState(
                    rules =
                        listOf(
                            FilterRule(
                                id = "rule-1",
                                name = "Project mail",
                                conditions =
                                    listOf(
                                        FilterCondition(
                                            FilterConditionField.SUBJECT,
                                            FilterComparator.CONTAINS,
                                            "Project",
                                        ),
                                    ),
                                actions =
                                    listOf(
                                        FilterAction(FilterActionType.MOVE, "Projects"),
                                    ),
                            ),
                        ),
                    vacationSupported = true,
                    vacation =
                        VacationSettings(
                            isEnabled = true,
                            subject = "Away",
                            textBody = "I will reply when I return.",
                        ),
                ),
            snackbarHostState = SnackbarHostState(),
            onBack = {},
            onAction = {},
        )
    }
}

private const val RAW_EDITOR_MIN_LINES = 12
