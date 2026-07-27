package dev.kosslan.mail.feature.calendar

import dev.kosslan.mail.core.model.CalendarEvent
import dev.kosslan.mail.core.model.CalendarEventKey
import dev.kosslan.mail.core.model.CalendarKey
import dev.kosslan.mail.core.model.TimeFormat
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class CalendarTimeTextTest {
    @Test
    fun `event start label follows the clock setting`() {
        val event = eventStartingAt(LocalDateTime.parse("2026-07-23T09:30:00"))

        assertEquals(
            "9:30 AM",
            eventStartTimeLabel(event, display(TimeFormat.TWELVE_HOUR), Locale.US),
        )
        assertEquals(
            "9:30",
            eventStartTimeLabel(event, display(TimeFormat.TWENTY_FOUR_HOUR), Locale.US),
        )
    }

    @Test
    fun `date and clock labels use the locale`() {
        val value =
            ZonedDateTime.of(LocalDateTime.parse("2026-07-23T14:00:00"), ZoneOffset.UTC)

        assertEquals("Thu, Jul 23", eventDateLabel(value, Locale.US))
        assertEquals("2:00 PM", clockLabel(value, display(TimeFormat.TWELVE_HOUR), Locale.US))
        assertEquals("14:00", clockLabel(value, display(TimeFormat.TWENTY_FOUR_HOUR), Locale.US))
    }

    private fun display(timeFormat: TimeFormat) = CalendarDisplayConfig(timeFormat = timeFormat)

    private fun eventStartingAt(localStart: LocalDateTime): CalendarEvent {
        val start = localStart.toInstant(ZoneOffset.UTC)
        return CalendarEvent(
            key = CalendarEventKey("local-account", "acc-1", "event"),
            serverId = "event",
            uid = "uid-event",
            calendarKeys = setOf(CalendarKey("local-account", "acc-1", "personal")),
            title = "Event",
            localStart = localStart,
            startInstant = start,
            endInstant = start.plusSeconds(3_600),
        )
    }
}
