package dev.kosslan.mail.feature.calendar.editor

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import dev.kosslan.mail.core.model.CalendarEventDraft
import dev.kosslan.mail.core.model.RecurrenceEditScope
import dev.kosslan.mail.core.ui.MailTheme
import dev.kosslan.mail.feature.calendar.CalendarAction
import dev.kosslan.mail.feature.calendar.CalendarMutationKind
import dev.kosslan.mail.feature.calendar.CalendarScopeRequest
import dev.kosslan.mail.feature.calendar.R
import dev.kosslan.mail.feature.calendar.previewCalendarState

@Composable
internal fun CalendarScopeDialog(
    request: CalendarScopeRequest,
    onAction: (CalendarAction) -> Unit,
) {
    AlertDialog(
        onDismissRequest = { onAction(CalendarAction.DismissScope) },
        title = {
            Text(
                stringResource(
                    if (request.kind == CalendarMutationKind.DELETE) {
                        R.string.calendar_delete_repeating
                    } else {
                        R.string.calendar_edit_repeating
                    },
                ),
            )
        },
        text = {
            Column {
                ScopeButton(R.string.calendar_scope_this, RecurrenceEditScope.THIS, onAction)
                ScopeButton(
                    R.string.calendar_scope_this_and_future,
                    RecurrenceEditScope.THIS_AND_FUTURE,
                    onAction,
                )
                ScopeButton(R.string.calendar_scope_all, RecurrenceEditScope.ALL, onAction)
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = { onAction(CalendarAction.DismissScope) }) {
                Text(stringResource(R.string.calendar_cancel))
            }
        },
    )
}

@Composable
private fun ScopeButton(
    label: Int,
    scope: RecurrenceEditScope,
    onAction: (CalendarAction) -> Unit,
) {
    TextButton(onClick = { onAction(CalendarAction.ScopeSelected(scope)) }) {
        Text(stringResource(label))
    }
}

@Preview(name = "Calendar scope light", showBackground = true)
@Composable
private fun CalendarScopeLightPreview() {
    MailTheme {
        CalendarScopeDialog(previewScopeRequest(), {})
    }
}

@Preview(name = "Calendar scope dark", showBackground = true)
@Composable
private fun CalendarScopeDarkPreview() {
    MailTheme(darkTheme = true) {
        CalendarScopeDialog(previewScopeRequest(), {})
    }
}

private fun previewScopeRequest(): CalendarScopeRequest {
    val event = previewCalendarState().events.first()
    return CalendarScopeRequest(
        event = event,
        draft =
            CalendarEventDraft(
                calendar = event.calendarKeys.first(),
                title = event.title,
                start = event.localStart,
            ),
        kind = CalendarMutationKind.UPDATE,
    )
}
