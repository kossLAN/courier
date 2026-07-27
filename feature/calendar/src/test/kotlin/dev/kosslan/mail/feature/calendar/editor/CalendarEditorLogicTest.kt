package dev.kosslan.mail.feature.calendar.editor

import dev.kosslan.mail.core.model.CalendarEvent
import dev.kosslan.mail.core.model.CalendarEventKey
import dev.kosslan.mail.core.model.CalendarItemType
import dev.kosslan.mail.core.model.CalendarKey
import dev.kosslan.mail.core.model.CalendarParticipant
import dev.kosslan.mail.core.model.CalendarRecurrenceFrequency
import dev.kosslan.mail.feature.calendar.CalendarEditorError
import dev.kosslan.mail.feature.calendar.CalendarEditorUiState
import dev.kosslan.mail.feature.calendar.CalendarMonthlyMode
import dev.kosslan.mail.feature.calendar.CalendarRecurrenceEnd
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarEditorLogicTest {
    @Test
    fun `editing a meeting retains participant identity and response state`() {
        val result = meeting().toCalendarEditor().toDraft()

        assertTrue(result is EditorDraftResult.Valid)
        val draft = (result as EditorDraftResult.Valid).draft
        assertEquals("organizer-id", draft.organizerParticipantId)
        assertEquals(
            listOf("guest-id" to "accepted"),
            draft.attendees.map { it.id to it.participationStatus },
        )
    }

    @Test
    fun `custom recurrence editor builds a yearly last weekday rule`() {
        val result =
            newCalendarEditor(
                type = CalendarItemType.EVENT,
                calendar = CalendarKey("local-account", "acc-1", "cal-1"),
                date = LocalDateTime.parse("2026-04-30T09:00:00").toLocalDate(),
            ).copy(
                title = "Tax deadline",
                recurrenceFrequency = CalendarRecurrenceFrequency.YEARLY,
                recurrenceMonthlyMode = CalendarMonthlyMode.NTH,
                recurrenceNth = "-1",
                recurrenceNthDay = "fr",
                recurrenceMonth = "4",
                recurrenceEnd = CalendarRecurrenceEnd.AFTER,
                recurrenceCount = "5",
            ).toDraft()

        assertTrue(result is EditorDraftResult.Valid)
        val recurrence = (result as EditorDraftResult.Valid).draft.recurrence
        assertEquals(5, recurrence?.count)
        assertEquals(setOf("4"), recurrence?.months)
        assertEquals("fr", recurrence?.daySelectors?.single()?.day)
        assertEquals(-1, recurrence?.daySelectors?.single()?.nthOfPeriod)
    }

    @Test
    fun `end time earlier than the start rolls past midnight`() {
        val editor = timedEditor(durationMinutes = "60")

        assertEquals(90L, editor.durationForEndTime(LocalTime.of(10, 30)))
        assertEquals(24 * 60L, editor.durationForEndTime(LocalTime.of(9, 0)))
        assertEquals(
            15 * 60L + 30,
            editor.durationForEndTime(LocalTime.of(0, 30)),
        )
    }

    @Test
    fun `end time picked on a multi-day event keeps its day span`() {
        // Three-day event: picking a new end time must not collapse it to
        // an under-24h duration.
        val editor = timedEditor(durationMinutes = (3 * 24 * 60).toString())

        assertEquals(
            3 * 24 * 60L + 90,
            editor.durationForEndTime(LocalTime.of(10, 30)),
        )
    }

    @Test
    fun `all day toggle rounds the duration to whole days and back`() {
        val editor = timedEditor(durationMinutes = "90")

        val allDay = editor.withAllDay(true)
        assertEquals("1440", allDay.durationMinutes)
        assertTrue(allDay.isAllDay)

        val multiDay =
            timedEditor(durationMinutes = (24 * 60 + 30).toString()).withAllDay(true)
        assertEquals((2 * 24 * 60).toString(), multiDay.durationMinutes)

        val timedAgain = allDay.withAllDay(false)
        assertEquals("60", timedAgain.durationMinutes)
    }

    @Test
    fun `parsed end derives from start and duration`() {
        val editor =
            newCalendarEditor(
                type = CalendarItemType.EVENT,
                calendar = CalendarKey("local-account", "acc-1", "cal-1"),
                date = LocalDateTime.parse("2026-07-23T09:00:00").toLocalDate(),
                time = LocalTime.of(23, 30),
            ).copy(durationMinutes = "60")

        assertEquals(LocalDateTime.parse("2026-07-24T00:30:00"), editor.parsedEnd())
    }

    @Test
    fun `invalid custom recurrence is rejected before mutation`() {
        val result =
            newCalendarEditor(
                type = CalendarItemType.EVENT,
                calendar = CalendarKey("local-account", "acc-1", "cal-1"),
                date = LocalDateTime.parse("2026-04-30T09:00:00").toLocalDate(),
            ).copy(
                title = "Invalid",
                recurrenceFrequency = CalendarRecurrenceFrequency.MONTHLY,
                recurrenceMonthDay = "32",
            ).toDraft()

        assertEquals(
            CalendarEditorError.RECURRENCE,
            (result as EditorDraftResult.Invalid).error,
        )
    }
}

private fun timedEditor(durationMinutes: String): CalendarEditorUiState = newCalendarEditor(
    type = CalendarItemType.EVENT,
    calendar = CalendarKey("local-account", "acc-1", "cal-1"),
    date = LocalDateTime.parse("2026-07-23T09:00:00").toLocalDate(),
    time = LocalTime.of(9, 0),
).copy(durationMinutes = durationMinutes)

private fun meeting(): CalendarEvent = CalendarEvent(
    key = CalendarEventKey("local-account", "acc-1", "event-1"),
    serverId = "event-1",
    uid = "uid-1",
    calendarKeys = setOf(CalendarKey("local-account", "acc-1", "cal-1")),
    title = "Meeting",
    localStart = LocalDateTime.parse("2026-07-23T10:00:00"),
    startInstant = Instant.parse("2026-07-23T14:00:00Z"),
    endInstant = Instant.parse("2026-07-23T15:00:00Z"),
    participants =
        listOf(
            CalendarParticipant(
                id = "organizer-id",
                email = "me@example.com",
                participationStatus = "accepted",
                isOrganizer = true,
            ),
            CalendarParticipant(
                id = "guest-id",
                name = "Guest",
                email = "guest@example.com",
                participationStatus = "accepted",
                expectsReply = false,
            ),
        ),
)
