package dev.kosslan.mail.feature.calendar.editor

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.model.Calendar
import dev.kosslan.mail.core.model.CalendarItemType
import dev.kosslan.mail.core.ui.R as CoreUiR
import dev.kosslan.mail.feature.calendar.CalendarAction
import dev.kosslan.mail.feature.calendar.CalendarDisplayConfig
import dev.kosslan.mail.feature.calendar.CalendarEditorUiState
import dev.kosslan.mail.feature.calendar.CalendarError
import dev.kosslan.mail.feature.calendar.R

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun CalendarEditorDialog(
    editor: CalendarEditorUiState,
    calendars: List<Calendar>,
    isSaving: Boolean,
    onAction: (CalendarAction) -> Unit,
    display: CalendarDisplayConfig = CalendarDisplayConfig(),
    error: CalendarError? = null,
) {
    ModalBottomSheet(
        onDismissRequest = { onAction(CalendarAction.DismissEditor) },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        CalendarEditorSheetContent(
            editor,
            calendars,
            isSaving,
            onAction,
            display = display,
            error = error,
        )
    }
}

@Composable
internal fun CalendarEditorSheetContent(
    editor: CalendarEditorUiState,
    calendars: List<Calendar>,
    isSaving: Boolean,
    onAction: (CalendarAction) -> Unit,
    modifier: Modifier = Modifier,
    display: CalendarDisplayConfig = CalendarDisplayConfig(),
    error: CalendarError? = null,
) {
    // Fill the sheet's own maximum height exactly: a fractional height makes
    // the fully-dragged sheet overshoot its content and snap back.
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .imePadding(),
    ) {
        CalendarEditorHeader(editor, isSaving, onAction)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        CalendarEditorFields(editor, calendars, display, isSaving, onAction, error = error)
    }
}

@Composable
private fun CalendarEditorHeader(
    editor: CalendarEditorUiState,
    isSaving: Boolean,
    onAction: (CalendarAction) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = { onAction(CalendarAction.DismissEditor) },
            enabled = !isSaving,
        ) {
            Icon(
                painter = painterResource(CoreUiR.drawable.ic_app_close),
                contentDescription = stringResource(R.string.calendar_cancel),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
        Text(
            text = stringResource(editor.titleResource()),
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
        )
        Button(
            onClick = { onAction(CalendarAction.SaveEditor) },
            enabled = !isSaving,
        ) {
            Text(stringResource(R.string.calendar_save))
        }
    }
}

private fun CalendarEditorUiState.titleResource(): Int = if (original == null) {
    if (type == CalendarItemType.TASK) {
        R.string.calendar_new_task
    } else {
        R.string.calendar_new_event
    }
} else {
    R.string.calendar_edit_item
}
