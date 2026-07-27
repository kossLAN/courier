package dev.kosslan.mail.core.data.calendar

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.model.Calendar
import dev.kosslan.mail.core.model.CalendarEvent
import dev.kosslan.mail.core.model.CalendarEventDraft
import dev.kosslan.mail.core.model.CalendarEventKey
import dev.kosslan.mail.core.model.CalendarKey
import dev.kosslan.mail.core.model.CalendarParticipationStatus
import dev.kosslan.mail.core.model.CalendarRange
import dev.kosslan.mail.core.model.RecurrenceEditScope
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class UnifiedCalendarRepositoryTest {
    @Test
    fun `calendars from every connected account merge into one list`() = runTest {
        val personal = RecordingCalendarRepository(calendars = listOf(calendar(PERSONAL)))
        val work = RecordingCalendarRepository(calendars = listOf(calendar(WORK)))
        val repository = unified(PERSONAL_ID to personal, WORK_ID to work)

        assertEquals(
            listOf(PERSONAL, WORK),
            repository.observeCalendars().first().map { it.key },
        )
    }

    @Test
    fun `an account without calendar support is simply absent`() = runTest {
        val personal = RecordingCalendarRepository(calendars = listOf(calendar(PERSONAL)))
        val repository = unified(PERSONAL_ID to personal)

        assertEquals(listOf(PERSONAL), repository.observeCalendars().first().map { it.key })
    }

    @Test
    fun `no connected account yields an empty calendar rather than a failure`() = runTest {
        val repository = UnifiedCalendarRepository(MutableStateFlow(emptyMap()))

        assertTrue(repository.observeCalendars().first().isEmpty())
        assertTrue(repository.observeEvents(julyRange()).first().isEmpty())
        assertEquals(AppResult.Success(Unit), repository.refresh())
    }

    @Test
    fun `each account only observes its own visible calendars`() = runTest {
        val personal = RecordingCalendarRepository()
        val work = RecordingCalendarRepository()
        val repository = unified(PERSONAL_ID to personal, WORK_ID to work)

        repository.observeEvents(julyRange(), setOf(PERSONAL, WORK)).first()

        assertEquals(setOf(PERSONAL), personal.lastVisibleCalendars)
        assertEquals(setOf(WORK), work.lastVisibleCalendars)
    }

    @Test
    fun `an account whose calendars are all hidden is never observed`() = runTest {
        val personal = RecordingCalendarRepository()
        val work = RecordingCalendarRepository()
        val repository = unified(PERSONAL_ID to personal, WORK_ID to work)

        repository.observeEvents(julyRange(), setOf(PERSONAL)).first()

        assertEquals(setOf(PERSONAL), personal.lastVisibleCalendars)
        // An empty set would have asked this account for every calendar it has.
        assertNull(work.lastVisibleCalendars)
    }

    @Test
    fun `merged events keep one stable order across accounts`() = runTest {
        val personal =
            RecordingCalendarRepository(
                events = listOf(event(PERSONAL, "late", "2026-07-02T09:00:00")),
            )
        val work =
            RecordingCalendarRepository(
                events = listOf(event(WORK, "early", "2026-07-01T09:00:00")),
            )
        val repository = unified(PERSONAL_ID to personal, WORK_ID to work)

        assertEquals(
            listOf("early", "late"),
            repository.observeEvents(julyRange()).first().map { it.serverId },
        )
    }

    @Test
    fun `a new event is created on the account owning its calendar`() = runTest {
        val personal = RecordingCalendarRepository()
        val work = RecordingCalendarRepository()
        val repository = unified(PERSONAL_ID to personal, WORK_ID to work)

        repository.createEvent(draft(WORK))

        assertNull(personal.createdDraft)
        assertEquals(WORK, work.createdDraft?.calendar)
    }

    @Test
    fun `an edit is routed to the account the event was made on`() = runTest {
        val personal = RecordingCalendarRepository()
        val work = RecordingCalendarRepository()
        val repository = unified(PERSONAL_ID to personal, WORK_ID to work)
        val existing = event(WORK, "standup", "2026-07-01T09:00:00")

        repository.updateEvent(existing, draft(WORK), RecurrenceEditScope.ALL)
        repository.deleteEvent(existing, RecurrenceEditScope.ALL)
        repository.rsvp(existing, "participant-1", CalendarParticipationStatus.ACCEPTED)

        assertEquals(existing, work.updatedEvent)
        assertEquals(existing, work.deletedEvent)
        assertEquals("participant-1", work.rsvpParticipantId)
        assertNull(personal.updatedEvent)
        assertNull(personal.deletedEvent)
        assertNull(personal.rsvpParticipantId)
    }

    @Test
    fun `retargeting an event at another account's calendar is rejected`() = runTest {
        val personal = RecordingCalendarRepository()
        val work = RecordingCalendarRepository()
        val repository = unified(PERSONAL_ID to personal, WORK_ID to work)

        val result =
            repository.updateEvent(
                event = event(WORK, "standup", "2026-07-01T09:00:00"),
                draft = draft(PERSONAL),
                scope = RecurrenceEditScope.ALL,
            )

        assertTrue((result as AppResult.Failure).error is AppError.Conflict)
        assertNull(work.updatedEvent)
        assertNull(personal.updatedEvent)
    }

    @Test
    fun `an import lands on the account owning the target calendar`() = runTest {
        val personal = RecordingCalendarRepository()
        val work = RecordingCalendarRepository()
        val repository = unified(PERSONAL_ID to personal, WORK_ID to work)

        repository.importIcs(byteArrayOf(1), PERSONAL)

        assertEquals(PERSONAL, personal.importedCalendar)
        assertNull(work.importedCalendar)
    }

    @Test
    fun `a write for a disconnected account fails instead of reaching another one`() = runTest {
        val personal = RecordingCalendarRepository()
        val repository = unified(PERSONAL_ID to personal)

        val result = repository.createEvent(draft(WORK))

        assertTrue((result as AppResult.Failure).error is AppError.Authentication)
        assertNull(personal.createdDraft)
    }

    @Test
    fun `every account refreshes even when one of them fails`() = runTest {
        val personal =
            RecordingCalendarRepository(refreshResult = AppResult.Failure(AppError.Network()))
        val work = RecordingCalendarRepository()
        val repository = unified(PERSONAL_ID to personal, WORK_ID to work)

        val result = repository.refresh()

        assertTrue((result as AppResult.Failure).error is AppError.Network)
        assertEquals(1, personal.refreshCount)
        assertEquals(1, work.refreshCount)
    }

    private fun unified(
        vararg sources: Pair<String, CalendarRepository>,
    ): UnifiedCalendarRepository = UnifiedCalendarRepository(MutableStateFlow(sources.toMap()))

    private fun calendar(key: CalendarKey): Calendar =
        Calendar(key = key, name = key.id, mayWrite = true)

    private fun draft(calendar: CalendarKey): CalendarEventDraft = CalendarEventDraft(
        calendar = calendar,
        title = "Stand-up",
        start = LocalDateTime.parse("2026-07-01T09:00:00"),
    )

    private fun event(calendar: CalendarKey, id: String, start: String): CalendarEvent {
        val localStart = LocalDateTime.parse(start)
        val startInstant = localStart.toInstant(ZoneOffset.UTC)
        return CalendarEvent(
            key = CalendarEventKey(calendar.localAccountId, calendar.accountId, id),
            serverId = id,
            uid = "uid-$id",
            calendarKeys = setOf(calendar),
            title = id,
            localStart = localStart,
            startInstant = startInstant,
            endInstant = startInstant.plusSeconds(3_600),
        )
    }

    private companion object {
        const val PERSONAL_ID = "account-personal"
        const val WORK_ID = "account-work"
        val PERSONAL = CalendarKey(PERSONAL_ID, "acc-1", "default")
        val WORK = CalendarKey(WORK_ID, "acc-1", "default")
    }
}

/**
 * Records what one account's repository was asked to do so the routing the
 * unified repository performs is observable.
 */
private class RecordingCalendarRepository(
    private val calendars: List<Calendar> = emptyList(),
    private val events: List<CalendarEvent> = emptyList(),
    private val refreshResult: AppResult<Unit> = AppResult.Success(Unit),
) : CalendarRepository {
    var lastVisibleCalendars: Set<CalendarKey>? = null
    var refreshCount = 0
    var createdDraft: CalendarEventDraft? = null
    var updatedEvent: CalendarEvent? = null
    var deletedEvent: CalendarEvent? = null
    var rsvpParticipantId: String? = null
    var importedCalendar: CalendarKey? = null

    override fun observeCalendars(): Flow<List<Calendar>> = MutableStateFlow(calendars)

    override fun observeEvents(
        range: CalendarRange,
        visibleCalendars: Set<CalendarKey>,
    ): Flow<List<CalendarEvent>> {
        lastVisibleCalendars = visibleCalendars
        return MutableStateFlow(events)
    }

    override suspend fun refresh(): AppResult<Unit> {
        refreshCount += 1
        return refreshResult
    }

    override suspend fun createEvent(draft: CalendarEventDraft): AppResult<CalendarEvent> {
        createdDraft = draft
        return AppResult.Failure(AppError.Storage("Not used"))
    }

    override suspend fun updateEvent(
        event: CalendarEvent,
        draft: CalendarEventDraft,
        scope: RecurrenceEditScope,
    ): AppResult<Unit> {
        updatedEvent = event
        return AppResult.Success(Unit)
    }

    override suspend fun deleteEvent(
        event: CalendarEvent,
        scope: RecurrenceEditScope,
    ): AppResult<Unit> {
        deletedEvent = event
        return AppResult.Success(Unit)
    }

    override suspend fun rsvp(
        event: CalendarEvent,
        participantId: String,
        status: CalendarParticipationStatus,
    ): AppResult<Unit> {
        rsvpParticipantId = participantId
        return AppResult.Success(Unit)
    }

    override suspend fun importIcs(bytes: ByteArray, calendar: CalendarKey): AppResult<Int> {
        importedCalendar = calendar
        return AppResult.Success(1)
    }
}
