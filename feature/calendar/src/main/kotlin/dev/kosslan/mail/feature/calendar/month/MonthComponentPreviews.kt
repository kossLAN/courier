package dev.kosslan.mail.feature.calendar.month

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import dev.kosslan.mail.core.ui.MailTheme
import dev.kosslan.mail.feature.calendar.PREVIEW_TODAY
import dev.kosslan.mail.feature.calendar.previewCalendarState
import java.time.YearMonth

@Preview(name = "Month grid light", showBackground = true)
@Composable
private fun MonthViewLightPreview() {
    MailTheme {
        CalendarMonthView(
            state = previewCalendarState(),
            month = YearMonth.from(PREVIEW_TODAY),
            today = PREVIEW_TODAY,
            onAction = {},
        )
    }
}

@Preview(name = "Month grid dark", showBackground = true)
@Composable
private fun MonthViewDarkPreview() {
    MailTheme(darkTheme = true) {
        CalendarMonthView(
            state = previewCalendarState(),
            month = YearMonth.from(PREVIEW_TODAY),
            today = PREVIEW_TODAY,
            onAction = {},
        )
    }
}

@Preview(name = "Day list light", showBackground = true)
@Composable
private fun MonthDayListLightPreview() {
    MailTheme {
        MonthDayList(state = previewCalendarState(), onAction = {})
    }
}

@Preview(name = "Day list dark", showBackground = true)
@Composable
private fun MonthDayListDarkPreview() {
    MailTheme(darkTheme = true) {
        MonthDayList(state = previewCalendarState(), onAction = {})
    }
}

@Preview(name = "Year overview light", showBackground = true)
@Composable
private fun YearViewLightPreview() {
    MailTheme {
        CalendarYearView(
            state = previewCalendarState(),
            today = PREVIEW_TODAY,
            onAction = {},
        )
    }
}

@Preview(name = "Year overview dark", showBackground = true)
@Composable
private fun YearViewDarkPreview() {
    MailTheme(darkTheme = true) {
        CalendarYearView(
            state = previewCalendarState(),
            today = PREVIEW_TODAY,
            onAction = {},
        )
    }
}
