package dev.kosslan.mail.feature.calendar

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import dev.kosslan.mail.core.ui.MailTheme

@Preview(name = "Calendar light", showBackground = true)
@Composable
private fun CalendarLightPreview() {
    MailTheme {
        CalendarScreen(previewCalendarState(), PREVIEW_TODAY, {}, {})
    }
}

@Preview(name = "Calendar dark", showBackground = true)
@Composable
private fun CalendarDarkPreview() {
    MailTheme(darkTheme = true) {
        CalendarScreen(previewCalendarState(), PREVIEW_TODAY, {}, {})
    }
}
