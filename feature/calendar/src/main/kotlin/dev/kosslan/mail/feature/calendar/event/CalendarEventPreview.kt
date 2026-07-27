package dev.kosslan.mail.feature.calendar.event

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import dev.kosslan.mail.core.ui.MailTheme
import dev.kosslan.mail.feature.calendar.previewCalendarState

@Preview(name = "Calendar event light", showBackground = true)
@Composable
private fun CalendarEventLightPreview() {
    MailTheme {
        CalendarEventDialog(
            previewCalendarState().events.first(),
            previewCalendarState().calendars.first(),
            previewCalendarState().display,
            {},
            {},
            {},
        )
    }
}

@Preview(name = "Calendar event dark", showBackground = true)
@Composable
private fun CalendarEventDarkPreview() {
    MailTheme(darkTheme = true) {
        CalendarEventDialog(
            previewCalendarState().events.first(),
            previewCalendarState().calendars.first(),
            previewCalendarState().display,
            {},
            {},
            {},
        )
    }
}
