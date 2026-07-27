package dev.kosslan.mail.feature.calendar.editor

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import dev.kosslan.mail.core.model.Calendar
import dev.kosslan.mail.core.model.CalendarItemType
import dev.kosslan.mail.core.model.CalendarKey
import dev.kosslan.mail.core.ui.MailTheme
import dev.kosslan.mail.feature.calendar.CalendarEditorUiState
import java.time.LocalDate

@Preview(name = "Calendar editor light", showBackground = true)
@Composable
private fun CalendarEditorLightPreview() {
    MailTheme {
        CalendarEditorDialog(previewEditor(), previewEditorCalendars(), false, {})
    }
}

@Preview(name = "Calendar editor dark", showBackground = true)
@Composable
private fun CalendarEditorDarkPreview() {
    MailTheme(darkTheme = true) {
        CalendarEditorDialog(previewEditor(), previewEditorCalendars(), false, {})
    }
}

internal fun previewEditorCalendars(): List<Calendar> = listOf(
    Calendar(CalendarKey("personal-account", "acc-1", "personal"), "Personal", mayWrite = true),
)

internal fun previewEditor(): CalendarEditorUiState = newCalendarEditor(
    type = CalendarItemType.EVENT,
    calendar = CalendarKey("personal-account", "acc-1", "personal"),
    date = PREVIEW_EDITOR_DATE,
).copy(title = "Design review", attendees = "guest@example.com")

private val PREVIEW_EDITOR_DATE: LocalDate = LocalDate.of(2026, 7, 23)
