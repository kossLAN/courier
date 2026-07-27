package dev.kosslan.mail.lib.jscalendar

import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CalendarUtilsTest {
    @Test
    fun `parses hours and minutes`() {
        assertEquals((60 + 30) * 60 * 1_000L, parseDuration("PT1H30M"))
    }

    @Test
    fun `parses days`() {
        assertEquals(2 * 24 * 60 * 60 * 1_000L, parseDuration("P2D"))
    }

    @Test
    fun `parses minutes only`() {
        assertEquals(45 * 60 * 1_000L, parseDuration("PT45M"))
    }

    @Test
    fun `returns 0 for undefined`() {
        assertEquals(0L, parseDuration(null))
    }

    @Test
    fun `returns 0 for malformed`() {
        assertEquals(0L, parseDuration("not-a-duration"))
    }

    @Test
    fun `parses floating local time without applying timezone shift`() {
        assertEquals(
            LocalDateTime.of(2026, 4, 20, 9, 0),
            parseLocalDateTime("2026-04-20T09:00:00"),
        )
    }

    @Test
    fun `falls back to start when utcStart is unparseable`() {
        assertEquals(9, getEventStartDate(event(utcStart = "garbage")).hour)
    }

    @Test
    fun `falls back to start + duration when utcEnd is unparseable`() {
        val value = event(utcEnd = "garbage", duration = "PT1H")
        assertEquals(60 * 60 * 1_000L, eventTimeRange(value).durationMillis)
    }

    @Test
    fun `maps 12h to an am-pm pattern and 24h or undefined to HH-mm`() {
        assertEquals("h:mm a", timePattern(TimeFormat.TWELVE_HOUR))
        assertEquals("HH:mm", timePattern(TimeFormat.TWENTY_FOUR_HOUR))
        assertEquals("HH:mm", timePattern(null))
    }

    @Test
    fun `returns start end allDay for a timed event with utcStart utcEnd`() {
        val range =
            eventTimeRange(
                event(
                    utcStart = "2026-04-20T09:00:00Z",
                    utcEnd = "2026-04-20T10:00:00Z",
                    duration = "PT1H",
                ),
            )

        assertFalse(range.allDay)
        assertEquals(60 * 60 * 1_000L, range.durationMillis)
    }

    @Test
    fun `falls back to start + duration when utcEnd missing`() {
        assertEquals(2 * 60 * 60 * 1_000L, eventTimeRange(event(duration = "PT2H")).durationMillis)
    }

    @Test
    fun `marks allDay when showWithoutTime`() {
        assertTrue(eventTimeRange(event(showWithoutTime = true, duration = "P1D")).allDay)
    }

    @Test
    fun `returns events that start on the given day`() {
        val result =
            eventsOnDay(
                listOf(
                    event(id = "a", start = "2026-04-20T09:00:00", duration = "PT1H"),
                    event(id = "b", start = "2026-04-21T09:00:00", duration = "PT1H"),
                ),
                LocalDate.of(2026, 4, 20),
            )

        assertEquals(listOf("a"), result.map(CalendarEvent::id))
    }

    @Test
    fun `returns multi-day events overlapping the given day`() {
        val result =
            eventsOnDay(
                listOf(
                    event(
                        id = "multi",
                        start = "2026-04-20T00:00:00",
                        showWithoutTime = true,
                        duration = "P3D",
                    ),
                ),
                LocalDate.of(2026, 4, 21),
            )

        assertEquals(listOf("multi"), result.map(CalendarEvent::id))
    }

    @Test
    fun `does not return events that start exactly at midnight of the next day`() {
        val result =
            eventsOnDay(
                listOf(
                    event(
                        id = "edge",
                        start = "2026-04-21T00:00:00",
                        duration = "PT1H",
                    ),
                ),
                LocalDate.of(2026, 4, 20),
            )

        assertTrue(result.isEmpty())
    }

    @Test
    fun `rounds up to whole days`() {
        assertEquals("P2D", normalizeAllDayDuration("PT25H"))
    }

    @Test
    fun `returns at least P1D`() {
        assertEquals("P1D", normalizeAllDayDuration("PT1H"))
    }

    @Test
    fun `returns undefined when input undefined`() {
        assertNull(normalizeAllDayDuration(null))
    }

    @Test
    fun `builds a one-day duration when same day`() {
        val start = LocalDate.of(2026, 4, 20)
        assertEquals("P1D", buildAllDayDuration(start, start))
    }

    @Test
    fun `builds a multi-day duration inclusive of end`() {
        assertEquals(
            "P3D",
            buildAllDayDuration(
                LocalDate.of(2026, 4, 20),
                LocalDate.of(2026, 4, 22),
            ),
        )
    }

    @Test
    fun `uses provided color when present`() {
        assertEquals("#ff0000", getCalendarColor(Calendar("x", color = "#ff0000")))
    }

    @Test
    fun `falls back to a deterministic palette color`() {
        val first = getCalendarColor(Calendar("cal-1"))
        val repeated = getCalendarColor(Calendar("cal-1"))
        assertEquals(first, repeated)
        assertTrue(first in CALENDAR_COLOR_PALETTE)
    }

    @Test
    fun `returns the first palette color when undefined`() {
        assertEquals(CALENDAR_COLOR_PALETTE.first(), getCalendarColor(null))
    }

    @Test
    fun `packs non-overlapping events into the same column`() {
        val layout =
            layoutOverlappingEvents(
                listOf(
                    event(
                        id = "a",
                        start = "2026-04-20T09:00:00",
                        utcStart = "2026-04-20T09:00:00Z",
                        utcEnd = "2026-04-20T10:00:00Z",
                        duration = "PT1H",
                    ),
                    event(
                        id = "b",
                        start = "2026-04-20T10:00:00",
                        utcStart = "2026-04-20T10:00:00Z",
                        utcEnd = "2026-04-20T11:00:00Z",
                        duration = "PT1H",
                    ),
                ),
                LocalDate.of(2026, 4, 20),
            )

        assertEquals(2, layout.size)
        assertEquals(0, layout[0].column)
        assertEquals(0, layout[1].column)
        assertEquals(1, layout[0].totalColumns)
    }

    @Test
    fun `places overlapping events into separate columns`() {
        val layout =
            layoutOverlappingEvents(
                listOf(
                    event(
                        id = "a",
                        start = "2026-04-20T09:00:00",
                        utcStart = "2026-04-20T09:00:00Z",
                        utcEnd = "2026-04-20T11:00:00Z",
                        duration = "PT2H",
                    ),
                    event(
                        id = "b",
                        start = "2026-04-20T10:00:00",
                        utcStart = "2026-04-20T10:00:00Z",
                        utcEnd = "2026-04-20T12:00:00Z",
                        duration = "PT2H",
                    ),
                ),
                LocalDate.of(2026, 4, 20),
            )

        assertEquals(listOf(0, 1), layout.map { it.column }.sorted())
        assertEquals(2, layout[0].totalColumns)
    }

    @Test
    fun `skips all-day events`() {
        val layout =
            layoutOverlappingEvents(
                listOf(event(id = "all", showWithoutTime = true, duration = "P1D")),
                LocalDate.of(2026, 4, 20),
            )

        assertTrue(layout.isEmpty())
    }
}

internal fun event(
    id: String = "e",
    start: String = "2026-04-20T09:00:00",
    duration: String? = null,
    utcStart: String? = null,
    utcEnd: String? = null,
    showWithoutTime: Boolean = false,
): CalendarEvent = CalendarEvent(
    id = id,
    uid = "u",
    title = "t",
    start = start,
    duration = duration,
    utcStart = utcStart,
    utcEnd = utcEnd,
    showWithoutTime = showWithoutTime,
    calendarIds = mapOf("cal-1" to true),
)
