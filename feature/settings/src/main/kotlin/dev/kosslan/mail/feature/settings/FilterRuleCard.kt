package dev.kosslan.mail.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.data.filter.FilterAction
import dev.kosslan.mail.core.data.filter.FilterActionType
import dev.kosslan.mail.core.data.filter.FilterComparator
import dev.kosslan.mail.core.data.filter.FilterCondition
import dev.kosslan.mail.core.data.filter.FilterConditionField
import dev.kosslan.mail.core.data.filter.FilterMatchType
import dev.kosslan.mail.core.data.filter.FilterRule

@Composable
internal fun FilterRuleCard(
    rule: FilterRule,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onChange: (FilterRule) -> Unit,
    onDelete: () -> Unit,
    onMove: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        if (rule.isReadOnly) {
            ExternalRule(rule)
        } else {
            EditableRule(
                rule = rule,
                canMoveUp = canMoveUp,
                canMoveDown = canMoveDown,
                onChange = onChange,
                onDelete = onDelete,
                onMove = onMove,
            )
        }
    }
}

@Composable
private fun ExternalRule(rule: FilterRule) {
    Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(rule.name, style = MaterialTheme.typography.titleMedium)
        Text(
            text =
                stringResource(
                    R.string.filters_external_rule,
                    rule.originLabel ?: stringResource(R.string.filters_external),
                ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        rule.rawBlock?.let { raw ->
            Text(
                text = raw.trim(),
                style = MaterialTheme.typography.bodySmall,
                maxLines = EXTERNAL_PREVIEW_LINES,
            )
        }
    }
}

@Composable
private fun EditableRule(
    rule: FilterRule,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onChange: (FilterRule) -> Unit,
    onDelete: () -> Unit,
    onMove: (Int) -> Unit,
) {
    Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = rule.name,
                onValueChange = { onChange(rule.copy(name = it)) },
                modifier = Modifier.weight(1f),
                label = { Text(stringResource(R.string.filters_rule_name)) },
                singleLine = true,
            )
            Switch(
                checked = rule.enabled,
                onCheckedChange = { onChange(rule.copy(enabled = it)) },
            )
        }
        MatchTypeSelector(rule, onChange)
        RuleConditions(rule, onChange)
        HorizontalDivider()
        RuleActions(rule, onChange)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Switch(
                checked = rule.stopProcessing,
                onCheckedChange = { onChange(rule.copy(stopProcessing = it)) },
            )
            Text(stringResource(R.string.filters_stop_processing))
        }
        RuleCardActions(canMoveUp, canMoveDown, onMove, onDelete)
    }
}

@Composable
private fun RuleConditions(rule: FilterRule, onChange: (FilterRule) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = stringResource(R.string.filters_conditions),
            style = MaterialTheme.typography.titleSmall,
        )
        rule.conditions.forEachIndexed { index, condition ->
            ConditionEditor(
                condition = condition,
                onChange = { changed ->
                    onChange(
                        rule.copy(
                            conditions = rule.conditions.replaced(index, changed),
                        ),
                    )
                },
                onDelete = {
                    onChange(rule.copy(conditions = rule.conditions.removed(index)))
                },
            )
        }
        TextButton(
            onClick = {
                onChange(
                    rule.copy(
                        conditions =
                            rule.conditions +
                                FilterCondition(
                                    FilterConditionField.SUBJECT,
                                    FilterComparator.CONTAINS,
                                    "",
                                ),
                    ),
                )
            },
        ) {
            Text(stringResource(R.string.filters_add_condition))
        }
    }
}

@Composable
private fun RuleActions(rule: FilterRule, onChange: (FilterRule) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = stringResource(R.string.filters_actions),
            style = MaterialTheme.typography.titleSmall,
        )
        rule.actions.forEachIndexed { index, action ->
            ActionEditor(
                action = action,
                onChange = { changed ->
                    onChange(rule.copy(actions = rule.actions.replaced(index, changed)))
                },
                onDelete = {
                    onChange(rule.copy(actions = rule.actions.removed(index)))
                },
            )
        }
        TextButton(
            onClick = {
                onChange(rule.copy(actions = rule.actions + FilterAction(FilterActionType.KEEP)))
            },
        ) {
            Text(stringResource(R.string.filters_add_action))
        }
    }
}

@Composable
private fun MatchTypeSelector(rule: FilterRule, onChange: (FilterRule) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = rule.matchType == FilterMatchType.ALL,
            onClick = { onChange(rule.copy(matchType = FilterMatchType.ALL)) },
            label = { Text(stringResource(R.string.filters_match_all)) },
        )
        FilterChip(
            selected = rule.matchType == FilterMatchType.ANY,
            onClick = { onChange(rule.copy(matchType = FilterMatchType.ANY)) },
            label = { Text(stringResource(R.string.filters_match_any)) },
        )
    }
}

@Composable
private fun RuleCardActions(
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMove: (Int) -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
    ) {
        TextButton(onClick = { onMove(-1) }, enabled = canMoveUp) {
            Text(stringResource(R.string.move_up))
        }
        TextButton(onClick = { onMove(1) }, enabled = canMoveDown) {
            Text(stringResource(R.string.move_down))
        }
        Button(onClick = onDelete) {
            Text(stringResource(R.string.delete))
        }
    }
}

private const val EXTERNAL_PREVIEW_LINES = 8
