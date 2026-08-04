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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.model.Calendar
import dev.kosslan.mail.core.model.CalendarItemType
import dev.kosslan.mail.core.ui.materialGroupArrangement
import dev.kosslan.mail.core.ui.materialGroupShape
import dev.kosslan.mail.feature.calendar.CalendarAction
import dev.kosslan.mail.feature.calendar.CalendarDisplayConfig
import dev.kosslan.mail.feature.calendar.CalendarEditorError
import dev.kosslan.mail.feature.calendar.CalendarEditorUiState
import dev.kosslan.mail.feature.calendar.CalendarError
import dev.kosslan.mail.feature.calendar.R
import dev.kosslan.mail.feature.calendar.messageResource

@Composable
internal fun ColumnScope.CalendarEditorFields(
    editor: CalendarEditorUiState,
    calendars: List<Calendar>,
    display: CalendarDisplayConfig,
    isSaving: Boolean,
    onAction: (CalendarAction) -> Unit,
    error: CalendarError? = null,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        EditorErrorNotice(editor.validationError, error)
        EditorTitle(editor, onAction)
        EditorSection(stringResource(R.string.calendar_section_schedule)) {
            EditorScheduleSection(editor, display, onAction)
        }
        EditorSection(stringResource(R.string.calendar_section_details)) {
            EditorDetailRows(editor, onAction)
        }
        EditorSection(stringResource(R.string.calendar_calendars)) {
            EditorCalendarChoice(editor, calendars, onAction)
        }
        EditorSection(stringResource(R.string.calendar_recurrence)) {
            EditorRecurrence(editor, onAction)
        }
        EditorPeopleSection(editor, onAction)
        EditorSection(stringResource(R.string.calendar_reminder_label)) {
            EditorReminderRow(
                value = editor.reminderMinutes,
                onChange = { onAction(CalendarAction.EditorReminderChanged(it)) },
            )
        }
        CalendarEditorDelete(editor, isSaving, onAction)
    }
}

/**
 * Save problems surface at the top of the sheet: a validation message or,
 * once the repository rejects a write, the failure itself. The screen's
 * snackbar sits behind this modal sheet, so without this row a failed save
 * looks like the button silently did nothing.
 */
@Composable
private fun EditorErrorNotice(validation: CalendarEditorError?, error: CalendarError?) {
    val message =
        when {
            validation != null -> stringResource(validation.editorMessageResource())
            error != null -> stringResource(error.messageResource())
            else -> return
        }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = materialGroupShape(index = 0, itemCount = 1),
        color = MaterialTheme.colorScheme.errorContainer,
    ) {
        Text(
            text = message,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            color = MaterialTheme.colorScheme.onErrorContainer,
            style = MaterialTheme.typography.bodyMedium,
        )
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
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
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
private fun EditorDetailRows(editor: CalendarEditorUiState, onAction: (CalendarAction) -> Unit) {
    Column(verticalArrangement = materialGroupArrangement()) {
        EditorFieldRow(
            label = stringResource(R.string.calendar_field_location),
            value = editor.location,
            onValueChange = { onAction(CalendarAction.EditorLocationChanged(it)) },
            shape = materialGroupShape(index = 0, itemCount = 2),
        )
        EditorFieldRow(
            label = stringResource(R.string.calendar_field_notes),
            value = editor.description,
            onValueChange = { onAction(CalendarAction.EditorDescriptionChanged(it)) },
            shape = materialGroupShape(index = 1, itemCount = 2),
            singleLine = false,
        )
    }
}

@Composable
private fun EditorPeopleSection(
    editor: CalendarEditorUiState,
    onAction: (CalendarAction) -> Unit,
) {
    if (editor.type == CalendarItemType.EVENT) {
        EditorSection(stringResource(R.string.calendar_section_guests)) {
            EditorFieldRow(
                label = stringResource(R.string.calendar_field_attendees),
                value = editor.attendees,
                onValueChange = { onAction(CalendarAction.EditorAttendeesChanged(it)) },
                isError = editor.validationError == CalendarEditorError.ATTENDEE,
                supportingText = stringResource(R.string.calendar_attendees_help),
            )
        }
    } else {
        EditorSection(stringResource(R.string.calendar_field_progress)) {
            EditorFieldRow(
                label = stringResource(R.string.calendar_field_progress),
                value = editor.progress,
                onValueChange = { onAction(CalendarAction.EditorProgressChanged(it)) },
            )
        }
    }
}

@Composable
private fun EditorCalendarChoice(
    editor: CalendarEditorUiState,
    calendars: List<Calendar>,
    onAction: (CalendarAction) -> Unit,
) {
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

private fun CalendarEditorError.editorMessageResource(): Int = when (this) {
    CalendarEditorError.TITLE -> R.string.calendar_validation_title
    CalendarEditorError.DATE_TIME -> R.string.calendar_validation_date_time
    CalendarEditorError.DURATION -> R.string.calendar_validation_duration
    CalendarEditorError.ATTENDEE -> R.string.calendar_validation_attendee
    CalendarEditorError.RECURRENCE -> R.string.calendar_validation_recurrence
}
