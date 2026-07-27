package dev.kosslan.mail.feature.calendar.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.model.TimeFormat
import dev.kosslan.mail.core.model.formatClockTime
import dev.kosslan.mail.core.ui.materialGroupArrangement
import dev.kosslan.mail.core.ui.materialGroupShape
import dev.kosslan.mail.feature.calendar.CalendarAction
import dev.kosslan.mail.feature.calendar.CalendarDisplayConfig
import dev.kosslan.mail.feature.calendar.CalendarEditorUiState
import dev.kosslan.mail.feature.calendar.R
import dev.kosslan.mail.feature.calendar.fullDateLabel

/** Apple-style grouped All-day / Starts / Ends rows backed by modal pickers. */
@Composable
internal fun EditorScheduleSection(
    editor: CalendarEditorUiState,
    display: CalendarDisplayConfig,
    onAction: (CalendarAction) -> Unit,
) {
    var openPicker by rememberSaveable { mutableStateOf<EditorPicker?>(null) }
    val rows = if (editor.isAllDay) ALL_DAY_ROW_COUNT else TIMED_ROW_COUNT
    Column(verticalArrangement = materialGroupArrangement()) {
        ScheduleRow(
            label = stringResource(R.string.calendar_all_day),
            shape = materialGroupShape(0, rows),
        ) {
            Switch(
                checked = editor.isAllDay,
                onCheckedChange = { onAction(CalendarAction.EditorAllDayChanged(it)) },
            )
        }
        EditorStartsRow(
            editor = editor,
            display = display,
            shape = materialGroupShape(1, rows),
            onOpenPicker = { openPicker = it },
        )
        if (!editor.isAllDay) {
            EditorEndsRow(
                editor = editor,
                display = display,
                shape = materialGroupShape(2, rows),
                onOpenPicker = { openPicker = it },
            )
        }
    }
    EditorPickerHost(
        picker = openPicker,
        editor = editor,
        display = display,
        onAction = onAction,
        onDismiss = { openPicker = null },
    )
}

@Composable
private fun EditorStartsRow(
    editor: CalendarEditorUiState,
    display: CalendarDisplayConfig,
    shape: Shape,
    onOpenPicker: (EditorPicker) -> Unit,
) {
    val locale = LocalLocale.current.platformLocale
    ScheduleRow(
        label = stringResource(R.string.calendar_field_starts),
        shape = shape,
        onClick = { onOpenPicker(EditorPicker.START_DATE) },
    ) {
        Text(
            text = fullDateLabel(editor.checkedStartDate(), locale),
            style = MaterialTheme.typography.bodyMedium,
        )
        if (!editor.isAllDay) {
            TextButton(onClick = { onOpenPicker(EditorPicker.START_TIME) }) {
                Text(
                    text =
                        formatClockTime(
                            editor.checkedStartTime(),
                            display.timeFormat,
                            locale,
                        ),
                )
            }
        }
    }
}

@Composable
private fun EditorEndsRow(
    editor: CalendarEditorUiState,
    display: CalendarDisplayConfig,
    shape: Shape,
    onOpenPicker: (EditorPicker) -> Unit,
) {
    val locale = LocalLocale.current.platformLocale
    ScheduleRow(
        label = stringResource(R.string.calendar_field_ends),
        shape = shape,
        onClick = { onOpenPicker(EditorPicker.END_TIME) },
    ) {
        val end = editor.checkedEnd()
        val label =
            if (end.toLocalDate() == editor.checkedStartDate()) {
                formatClockTime(end.toLocalTime(), display.timeFormat, locale)
            } else {
                stringResource(
                    R.string.calendar_date_at_time,
                    fullDateLabel(end.toLocalDate(), locale),
                    formatClockTime(end.toLocalTime(), display.timeFormat, locale),
                )
            }
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ScheduleRow(
    label: String,
    shape: Shape,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit,
) {
    val base = Modifier.fillMaxWidth()
    Surface(
        modifier = if (onClick == null) base else base.clickable(onClick = onClick),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyLarge)
            Row(verticalAlignment = Alignment.CenterVertically) {
                trailing()
            }
        }
    }
}

@Composable
private fun EditorPickerHost(
    picker: EditorPicker?,
    editor: CalendarEditorUiState,
    display: CalendarDisplayConfig,
    onAction: (CalendarAction) -> Unit,
    onDismiss: () -> Unit,
) {
    when (picker) {
        EditorPicker.START_DATE ->
            EditorDatePickerDialog(
                initial = editor.checkedStartDate(),
                onConfirm = { onAction(CalendarAction.EditorDateChanged(it.toString())) },
                onDismiss = onDismiss,
            )

        EditorPicker.START_TIME ->
            EditorTimePickerDialog(
                initial = editor.parsedStartTime(),
                is24Hour = display.timeFormat == TimeFormat.TWENTY_FOUR_HOUR,
                onConfirm = { onAction(CalendarAction.EditorTimeChanged(editorTimeValue(it))) },
                onDismiss = onDismiss,
            )

        EditorPicker.END_TIME ->
            EditorTimePickerDialog(
                initial = editor.parsedEnd()?.toLocalTime(),
                is24Hour = display.timeFormat == TimeFormat.TWENTY_FOUR_HOUR,
                onConfirm = { end ->
                    editor.durationForEndTime(end)?.let { minutes ->
                        onAction(
                            CalendarAction.EditorDurationChanged(minutes.toString()),
                        )
                    }
                },
                onDismiss = onDismiss,
            )

        null -> Unit
    }
}

private const val ALL_DAY_ROW_COUNT = 2
private const val TIMED_ROW_COUNT = 3
