package dev.kosslan.mail.feature.calendar

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import dev.kosslan.mail.core.ui.MailTheme
import dev.kosslan.mail.feature.calendar.calendars.CalendarListSheetContent

@Preview(name = "Top bar light", showBackground = true)
@Composable
private fun CalendarTopBarLightPreview() {
    MailTheme {
        CalendarTopBar(
            state = previewCalendarState(),
            canWrite = true,
            onBack = {},
            onAction = {},
        )
    }
}

@Preview(name = "Top bar dark", showBackground = true)
@Composable
private fun CalendarTopBarDarkPreview() {
    MailTheme(darkTheme = true) {
        CalendarTopBar(
            state = previewCalendarState(),
            canWrite = true,
            onBack = {},
            onAction = {},
        )
    }
}

@Preview(name = "Bottom dock light", showBackground = true)
@Composable
private fun CalendarBottomDockLightPreview() {
    MailTheme {
        CalendarBottomDock(
            state = previewCalendarState(),
            todayDayOfMonth = PREVIEW_TODAY.dayOfMonth,
            onOpenCalendars = {},
            onAction = {},
        )
    }
}

@Preview(name = "Bottom dock dark", showBackground = true)
@Composable
private fun CalendarBottomDockDarkPreview() {
    MailTheme(darkTheme = true) {
        CalendarBottomDock(
            state = previewCalendarState(),
            todayDayOfMonth = PREVIEW_TODAY.dayOfMonth,
            onOpenCalendars = {},
            onAction = {},
        )
    }
}

@Preview(name = "Calendars sheet light", showBackground = true)
@Composable
private fun CalendarListSheetLightPreview() {
    MailTheme {
        CalendarListSheetContent(state = previewCalendarState(), onAction = {})
    }
}

@Preview(name = "Calendars sheet dark", showBackground = true)
@Composable
private fun CalendarListSheetDarkPreview() {
    MailTheme(darkTheme = true) {
        CalendarListSheetContent(state = previewCalendarState(), onAction = {})
    }
}
