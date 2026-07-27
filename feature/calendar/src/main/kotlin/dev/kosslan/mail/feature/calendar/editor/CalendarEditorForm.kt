package dev.kosslan.mail.feature.calendar.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.model.Calendar
import dev.kosslan.mail.core.model.CalendarItemType
import dev.kosslan.mail.core.model.TimeFormat
import dev.kosslan.mail.core.model.formatClockTime
import dev.kosslan.mail.core.ui.materialGroupArrangement
import dev.kosslan.mail.core.ui.materialGroupShape
import dev.kosslan.mail.feature.calendar.CalendarAction
import dev.kosslan.mail.feature.calendar.CalendarDisplayConfig
import dev.kosslan.mail.feature.calendar.CalendarEditorError
import dev.kosslan.mail.feature.calendar.CalendarEditorUiState
import dev.kosslan.mail.feature.calendar.R
import dev.kosslan.mail.feature.calendar.fullDateLabel
import java.time.LocalDate

@Composable
internal fun ColumnScope.CalendarEditorFields(
    editor: CalendarEditorUiState,
    calendars: List<Calendar>,
    display: CalendarDisplayConfig,
    isSaving: Boolean,
    onAction: (CalendarAction) -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        EditorTitle(editor, onAction)
        OutlinedTextField(
            value = editor.location,
            onValueChange = { onAction(CalendarAction.EditorLocationChanged(it)) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.calendar_field_location)) },
            singleLine = true,
        )
        EditorScheduleSection(editor, display, onAction)
        EditorCalendarChoice(editor, calendars, onAction)
        EditorRecurrence(editor, onAction)
        EditorParticipants(editor, onAction)
        OutlinedTextField(
            value = editor.reminderMinutes,
            onValueChange = { onAction(CalendarAction.EditorReminderChanged(it)) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.calendar_field_reminder)) },
            singleLine = true,
        )
        OutlinedTextField(
            value = editor.description,
            onValueChange = { onAction(CalendarAction.EditorDescriptionChanged(it)) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.calendar_field_notes)) },
            maxLines = 3,
        )
        editor.validationError?.let {
            Text(
                text = stringResource(it.messageResource()),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        CalendarEditorDelete(editor, isSaving, onAction)
    }
}

@Composable
private fun EditorTitle(editor: CalendarEditorUiState, onAction: (CalendarAction) -> Unit) {
    val textStyle =
        MaterialTheme.typography.headlineSmall.copy(
            color =
                if (editor.validationError == CalendarEditorError.TITLE) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
        )
    BasicTextField(
        value = editor.title,
        onValueChange = { onAction(CalendarAction.EditorTitleChanged(it)) },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
        textStyle = textStyle,
        singleLine = true,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        decorationBox = { innerField ->
            if (editor.title.isEmpty()) {
                Text(
                    text = stringResource(R.string.calendar_field_title),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.headlineSmall,
                )
            }
            innerField()
        },
    )
}

@Composable
private fun CalendarEditorDelete(
    editor: CalendarEditorUiState,
    isSaving: Boolean,
    onAction: (CalendarAction) -> Unit,
) {
    if (editor.original != null) {
        Box(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            TextButton(
                onClick = { onAction(CalendarAction.DeleteRequested) },
                enabled = !isSaving,
            ) {
                Text(
                    text = stringResource(R.string.calendar_delete),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun EditorParticipants(editor: CalendarEditorUiState, onAction: (CalendarAction) -> Unit) {
    if (editor.type == CalendarItemType.EVENT) {
        OutlinedTextField(
            value = editor.attendees,
            onValueChange = { onAction(CalendarAction.EditorAttendeesChanged(it)) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.calendar_field_attendees)) },
            supportingText = { Text(stringResource(R.string.calendar_attendees_help)) },
            isError = editor.validationError == CalendarEditorError.ATTENDEE,
        )
    } else {
        OutlinedTextField(
            value = editor.progress,
            onValueChange = { onAction(CalendarAction.EditorProgressChanged(it)) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.calendar_field_progress)) },
            singleLine = true,
        )
    }
}

@Composable
private fun EditorCalendarChoice(
    editor: CalendarEditorUiState,
    calendars: List<Calendar>,
    onAction: (CalendarAction) -> Unit,
) {
    Column {
        Text(
            stringResource(R.string.calendar_calendars),
            style = MaterialTheme.typography.labelLarge,
        )
        // A new item can land on any account's calendar, but an existing one
        // cannot move between accounts — CalendarEvent/set has no such
        // operation — so editing offers only its own account's calendars.
        val choices =
            calendars.filter { calendar ->
                calendar.mayWrite &&
                    (
                        editor.original == null ||
                            calendar.key.localAccountId == editor.calendar.localAccountId
                        )
            }
        LazyRow {
            items(choices, key = { it.key.toString() }) { calendar ->
                FilterChip(
                    selected = calendar.key == editor.calendar,
                    onClick = { onAction(CalendarAction.EditorCalendarChanged(calendar.key)) },
                    label = { Text(calendar.name) },
                    modifier = Modifier.padding(end = 8.dp),
                )
            }
        }
    }
}

private fun CalendarEditorError.messageResource(): Int = when (this) {
    CalendarEditorError.TITLE -> R.string.calendar_validation_title
    CalendarEditorError.DATE_TIME -> R.string.calendar_validation_date_time
    CalendarEditorError.DURATION -> R.string.calendar_validation_duration
    CalendarEditorError.ATTENDEE -> R.string.calendar_validation_attendee
    CalendarEditorError.RECURRENCE -> R.string.calendar_validation_recurrence
}
