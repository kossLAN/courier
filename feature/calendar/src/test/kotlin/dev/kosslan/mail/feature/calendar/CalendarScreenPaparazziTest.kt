package dev.kosslan.mail.feature.calendar

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import dev.kosslan.mail.core.ui.MailTheme
import dev.kosslan.mail.feature.calendar.calendars.CalendarListSheetContent
import dev.kosslan.mail.feature.calendar.editor.CalendarEditorSheetContent
import dev.kosslan.mail.feature.calendar.editor.previewEditor
import dev.kosslan.mail.feature.calendar.editor.previewEditorCalendars
import dev.kosslan.mail.feature.calendar.event.CalendarEventSheetContent
import org.junit.Rule
import org.junit.Test

class CalendarScreenPaparazziTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)

    @Test
    fun `calendar light`() {
        paparazzi.snapshot {
            SnapshotCalendar(darkTheme = false)
        }
    }

    @Test
    fun `calendar dark`() {
        paparazzi.snapshot {
            SnapshotCalendar(darkTheme = true)
        }
    }

    @Test
    fun `year overview light`() {
        paparazzi.snapshot {
            SnapshotYearOverview(darkTheme = false)
        }
    }

    @Test
    fun `year overview dark`() {
        paparazzi.snapshot {
            SnapshotYearOverview(darkTheme = true)
        }
    }

    @Test
    fun `event details light`() {
        paparazzi.snapshot {
            SnapshotEventDetails(darkTheme = false)
        }
    }

    @Test
    fun `event details dark`() {
        paparazzi.snapshot {
            SnapshotEventDetails(darkTheme = true)
        }
    }

    @Test
    fun `calendar list sheet light`() {
        paparazzi.snapshot {
            SnapshotCalendarListSheet(darkTheme = false)
        }
    }

    @Test
    fun `calendar list sheet dark`() {
        paparazzi.snapshot {
            SnapshotCalendarListSheet(darkTheme = true)
        }
    }

    @Test
    fun `event editor light`() {
        paparazzi.snapshot {
            SnapshotEventEditor(darkTheme = false)
        }
    }

    @Test
    fun `event editor dark`() {
        paparazzi.snapshot {
            SnapshotEventEditor(darkTheme = true)
        }
    }
}

class CalendarScreenLargeFontPaparazziTest {
    @get:Rule
    val paparazzi =
        Paparazzi(
            deviceConfig = DeviceConfig.PIXEL_5.copy(fontScale = 1.5f),
        )

    @Test
    fun `calendar light large font`() {
        paparazzi.snapshot {
            SnapshotCalendar(darkTheme = false)
        }
    }

    @Test
    fun `calendar dark large font`() {
        paparazzi.snapshot {
            SnapshotCalendar(darkTheme = true)
        }
    }
}

@Composable
private fun SnapshotCalendar(darkTheme: Boolean) {
    CompositionLocalProvider(LocalInspectionMode provides true) {
        MailTheme(darkTheme = darkTheme) {
            CalendarScreen(previewCalendarState(), PREVIEW_TODAY, {}, {})
        }
    }
}

@Composable
private fun SnapshotYearOverview(darkTheme: Boolean) {
    CompositionLocalProvider(LocalInspectionMode provides true) {
        MailTheme(darkTheme = darkTheme) {
            CalendarScreen(
                state = previewCalendarState().copy(view = CalendarView.YEAR),
                onAction = {},
                onBack = {},
                today = PREVIEW_TODAY,
            )
        }
    }
}

@Composable
private fun SnapshotEventDetails(darkTheme: Boolean) {
    CompositionLocalProvider(LocalInspectionMode provides true) {
        MailTheme(darkTheme = darkTheme) {
            val state = previewCalendarState()
            Surface(modifier = Modifier.fillMaxSize()) {
                CalendarEventSheetContent(
                    event = state.events.first(),
                    calendar = state.calendars.last(),
                    display = state.display,
                    onEdit = {},
                    onRsvp = {},
                    onDismiss = {},
                )
            }
        }
    }
}

@Composable
private fun SnapshotCalendarListSheet(darkTheme: Boolean) {
    CompositionLocalProvider(LocalInspectionMode provides true) {
        MailTheme(darkTheme = darkTheme) {
            Surface(modifier = Modifier.fillMaxSize()) {
                CalendarListSheetContent(previewCalendarState(), {})
            }
        }
    }
}

@Composable
private fun SnapshotEventEditor(darkTheme: Boolean) {
    CompositionLocalProvider(LocalInspectionMode provides true) {
        MailTheme(darkTheme = darkTheme) {
            Surface(modifier = Modifier.fillMaxSize()) {
                CalendarEditorSheetContent(
                    editor = previewEditor(),
                    calendars = previewEditorCalendars(),
                    isSaving = false,
                    onAction = {},
                )
            }
        }
    }
}
