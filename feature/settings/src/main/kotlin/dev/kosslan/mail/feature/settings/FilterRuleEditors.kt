package dev.kosslan.mail.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.data.filter.FilterAction
import dev.kosslan.mail.core.data.filter.FilterActionType
import dev.kosslan.mail.core.data.filter.FilterCondition
import dev.kosslan.mail.core.data.filter.FilterConditionField

@Composable
internal fun ConditionEditor(
    condition: FilterCondition,
    onChange: (FilterCondition) -> Unit,
    onDelete: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SelectionMenu(
                selected = condition.field,
                options = FilterConditionField.entries,
                labelResource = ::fieldLabelResource,
                onSelect = { field ->
                    onChange(
                        condition.copy(
                            field = field,
                            comparator = field.defaultComparator(condition.comparator),
                        ),
                    )
                },
            )
            SelectionMenu(
                selected = condition.comparator,
                options = condition.field.comparators(),
                labelResource = ::comparatorLabelResource,
                onSelect = { onChange(condition.copy(comparator = it)) },
            )
            TextButton(onClick = onDelete) {
                Text(stringResource(R.string.delete))
            }
        }
        if (condition.field == FilterConditionField.HEADER) {
            OutlinedTextField(
                value = condition.headerName.orEmpty(),
                onValueChange = { onChange(condition.copy(headerName = it)) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.filters_header_name)) },
                singleLine = true,
            )
        }
        OutlinedTextField(
            value = condition.value,
            onValueChange = { onChange(condition.copy(value = it)) },
            modifier = Modifier.fillMaxWidth(),
            label = {
                Text(
                    stringResource(
                        if (condition.field == FilterConditionField.SIZE) {
                            R.string.filters_size_bytes
                        } else {
                            R.string.filters_value
                        },
                    ),
                )
            },
            singleLine = true,
        )
    }
}

@Composable
internal fun ActionEditor(
    action: FilterAction,
    onChange: (FilterAction) -> Unit,
    onDelete: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SelectionMenu(
                selected = action.type,
                options = FilterActionType.entries,
                labelResource = ::actionLabelResource,
                onSelect = {
                    onChange(
                        FilterAction(
                            type = it,
                            value = action.value.takeIf { _ -> it.requiresValue() },
                        ),
                    )
                },
            )
            TextButton(onClick = onDelete) {
                Text(stringResource(R.string.delete))
            }
        }
        if (action.type.requiresValue()) {
            OutlinedTextField(
                value = action.value.orEmpty(),
                onValueChange = { onChange(action.copy(value = it)) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(action.type.valueLabelResource())) },
                singleLine = true,
            )
        }
    }
}

@Composable
private fun <Value> SelectionMenu(
    selected: Value,
    options: List<Value>,
    labelResource: (Value) -> Int,
    onSelect: (Value) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { expanded = true }) {
            Text(stringResource(labelResource(selected)))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(stringResource(labelResource(option))) },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}

internal fun <Value> List<Value>.replaced(index: Int, value: Value): List<Value> =
    toMutableList().apply { set(index, value) }

internal fun <Value> List<Value>.removed(index: Int): List<Value> =
    toMutableList().apply { removeAt(index) }
