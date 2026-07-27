package dev.kosslan.mail.feature.calendar

import dev.kosslan.mail.core.model.CalendarEvent
import dev.kosslan.mail.core.model.CalendarEventKey
import dev.kosslan.mail.core.model.CalendarKey
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class CalendarEventIndexTest {
    @Test
    fun `multi day events appear on every covered day`() {
        val days = (22..25).map { LocalDate.of(2026, 7, it) }
        val index =
            eventsByDay(
                listOf(
                    event("span", "2026-07-22T22:00:00Z", "2026-07-24T02:00:00Z"),
                    event("single", "2026-07-23T09:00:00Z", "2026-07-23T10:00:00Z"),
                ),
                days,
                ZoneOffset.UTC,
            )

        assertEquals(listOf("span"), index.getValue(LocalDate.of(2026, 7, 22)).ids())
        assertEquals(
            listOf("span", "single"),
            index.getValue(LocalDate.of(2026, 7, 23)).ids(),
        )
        assertEquals(listOf("span"), index.getValue(LocalDate.of(2026, 7, 24)).ids())
        assertEquals(emptyList<String>(), index.getValue(LocalDate.of(2026, 7, 25)).ids())
    }

    @Test
    fun `buckets are sorted by start instant`() {
        val day = LocalDate.of(2026, 7, 23)
        val index =
            eventsByDay(
                listOf(
                    event("later", "2026-07-23T12:00:00Z", "2026-07-23T13:00:00Z"),
                    event("earlier", "2026-07-23T09:00:00Z", "2026-07-23T10:00:00Z"),
                ),
                listOf(day),
                ZoneOffset.UTC,
            )

        assertEquals(listOf("earlier", "later"), index.getValue(day).ids())
    }

    private fun List<CalendarEvent>.ids(): List<String> = map(CalendarEvent::serverId)

    private fun event(id: String, start: String, end: String): CalendarEvent {
        val startInstant = Instant.parse(start)
        return CalendarEvent(
            key = CalendarEventKey("local-account", "acc-1", id),
            serverId = id,
            uid = "uid-$id",
            calendarKeys = setOf(CalendarKey("local-account", "acc-1", "personal")),
            title = id,
            localStart = LocalDateTime.ofInstant(startInstant, ZoneOffset.UTC),
            startInstant = startInstant,
            endInstant = Instant.parse(end),
        )
    }
}
