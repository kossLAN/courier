package dev.kosslan.mail.feature.calendar.editor

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.model.CalendarRecurrenceFrequency
import dev.kosslan.mail.feature.calendar.CalendarAction
import dev.kosslan.mail.feature.calendar.CalendarEditorError
import dev.kosslan.mail.feature.calendar.CalendarEditorUiState
import dev.kosslan.mail.feature.calendar.CalendarMonthlyMode
import dev.kosslan.mail.feature.calendar.CalendarRecurrenceEnd
import dev.kosslan.mail.feature.calendar.R

@Composable
internal fun EditorRecurrence(editor: CalendarEditorUiState, onAction: (CalendarAction) -> Unit) {
    Column {
        Text(
            stringResource(R.string.calendar_recurrence),
            style = MaterialTheme.typography.labelLarge,
        )
        FrequencyChips(editor, onAction)
        if (editor.recurrenceFrequency != null) {
            OutlinedTextField(
                value = editor.recurrenceInterval,
                onValueChange = {
                    onAction(CalendarAction.EditorRecurrenceIntervalChanged(it))
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.calendar_recurrence_interval)) },
                isError = editor.validationError == CalendarEditorError.RECURRENCE,
                singleLine = true,
            )
            RecurrencePattern(editor, onAction)
            RecurrenceEnd(editor, onAction)
        }
    }
}

@Composable
private fun FrequencyChips(editor: CalendarEditorUiState, onAction: (CalendarAction) -> Unit) {
    LazyRow {
        item {
            RecurrenceChip(
                selected = editor.recurrenceFrequency == null,
                label = R.string.calendar_recurrence_none,
                onClick = { onAction(CalendarAction.EditorRecurrenceChanged(null)) },
            )
        }
        items(CalendarRecurrenceFrequency.entries) { frequency ->
            RecurrenceChip(
                selected = editor.recurrenceFrequency == frequency,
                label = frequency.labelResource(),
                onClick = { onAction(CalendarAction.EditorRecurrenceChanged(frequency)) },
            )
        }
    }
}

@Composable
private fun RecurrencePattern(editor: CalendarEditorUiState, onAction: (CalendarAction) -> Unit) {
    when (editor.recurrenceFrequency) {
        CalendarRecurrenceFrequency.WEEKLY -> WeekDayChips(editor, onAction)

        CalendarRecurrenceFrequency.MONTHLY,
        CalendarRecurrenceFrequency.YEARLY,
        -> MonthlyPattern(editor, onAction)

        else -> Unit
    }
}

@Composable
private fun WeekDayChips(editor: CalendarEditorUiState, onAction: (CalendarAction) -> Unit) {
    LazyRow {
        items(WEEK_DAYS) { day ->
            RecurrenceChip(
                selected = day.wireValue in editor.recurrenceWeekDays,
                label = day.label,
                onClick = {
                    onAction(
                        CalendarAction.EditorRecurrenceWeekDayChanged(
                            day = day.wireValue,
                            selected = day.wireValue !in editor.recurrenceWeekDays,
                        ),
                    )
                },
            )
        }
    }
}

@Composable
private fun MonthlyPattern(editor: CalendarEditorUiState, onAction: (CalendarAction) -> Unit) {
    Column {
        if (editor.recurrenceFrequency == CalendarRecurrenceFrequency.YEARLY) {
            OutlinedTextField(
                value = editor.recurrenceMonth,
                onValueChange = { onAction(CalendarAction.EditorRecurrenceMonthChanged(it)) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.calendar_recurrence_month)) },
                isError = editor.validationError == CalendarEditorError.RECURRENCE,
                singleLine = true,
            )
        }
        Row {
            CalendarMonthlyMode.entries.forEach { mode ->
                RecurrenceChip(
                    selected = editor.recurrenceMonthlyMode == mode,
                    label = mode.labelResource(),
                    onClick = {
                        onAction(CalendarAction.EditorRecurrenceMonthlyModeChanged(mode))
                    },
                )
            }
        }
        if (editor.recurrenceMonthlyMode == CalendarMonthlyMode.DAY) {
            OutlinedTextField(
                value = editor.recurrenceMonthDay,
                onValueChange = { onAction(CalendarAction.EditorRecurrenceMonthDayChanged(it)) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.calendar_recurrence_month_day)) },
                isError = editor.validationError == CalendarEditorError.RECURRENCE,
                singleLine = true,
            )
        } else {
            NthPattern(editor, onAction)
        }
    }
}

@Composable
private fun NthPattern(editor: CalendarEditorUiState, onAction: (CalendarAction) -> Unit) {
    Column {
        LazyRow {
            items(NTH_VALUES) { value ->
                RecurrenceChip(
                    selected = editor.recurrenceNth == value.value.toString(),
                    label = value.label,
                    onClick = {
                        onAction(
                            CalendarAction.EditorRecurrenceNthChanged(value.value.toString()),
                        )
                    },
                )
            }
        }
        LazyRow {
            items(WEEK_DAYS) { day ->
                RecurrenceChip(
                    selected = editor.recurrenceNthDay == day.wireValue,
                    label = day.label,
                    onClick = {
                        onAction(CalendarAction.EditorRecurrenceNthDayChanged(day.wireValue))
                    },
                )
            }
        }
    }
}

@Composable
private fun RecurrenceEnd(editor: CalendarEditorUiState, onAction: (CalendarAction) -> Unit) {
    Column {
        Text(
            stringResource(R.string.calendar_recurrence_ends),
            style = MaterialTheme.typography.labelLarge,
        )
        LazyRow {
            items(CalendarRecurrenceEnd.entries) { end ->
                RecurrenceChip(
                    selected = editor.recurrenceEnd == end,
                    label = end.labelResource(),
                    onClick = { onAction(CalendarAction.EditorRecurrenceEndChanged(end)) },
                )
            }
        }
        when (editor.recurrenceEnd) {
            CalendarRecurrenceEnd.ON ->
                OutlinedTextField(
                    value = editor.recurrenceUntilDate,
                    onValueChange = {
                        onAction(CalendarAction.EditorRecurrenceUntilChanged(it))
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.calendar_recurrence_until_date)) },
                    isError = editor.validationError == CalendarEditorError.RECURRENCE,
                    singleLine = true,
                )

            CalendarRecurrenceEnd.AFTER ->
                OutlinedTextField(
                    value = editor.recurrenceCount,
                    onValueChange = {
                        onAction(CalendarAction.EditorRecurrenceCountChanged(it))
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.calendar_recurrence_count)) },
                    isError = editor.validationError == CalendarEditorError.RECURRENCE,
                    singleLine = true,
                )

            CalendarRecurrenceEnd.NEVER -> Unit
        }
    }
}

@Composable
private fun RecurrenceChip(selected: Boolean, @StringRes label: Int, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(stringResource(label)) },
        modifier = Modifier.padding(end = 8.dp),
    )
}
