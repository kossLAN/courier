package dev.kosslan.mail.core.data.calendar

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.model.Calendar
import dev.kosslan.mail.core.model.CalendarEvent
import dev.kosslan.mail.core.model.CalendarEventDraft
import dev.kosslan.mail.core.model.CalendarKey
import dev.kosslan.mail.core.model.CalendarParticipationStatus
import dev.kosslan.mail.core.model.CalendarRange
import dev.kosslan.mail.core.model.RecurrenceEditScope
import kotlinx.coroutines.flow.Flow

/** Cache-first calendar data boundary exposed to feature modules. */
public interface CalendarRepository {
    /** Observes primary and shared calendar metadata. */
    public fun observeCalendars(): Flow<List<Calendar>>

    /**
     * Observes client-expanded events overlapping [range].
     *
     * An empty [visibleCalendars] set means every cached calendar.
     */
    public fun observeEvents(
        range: CalendarRange,
        visibleCalendars: Set<CalendarKey> = emptySet(),
    ): Flow<List<CalendarEvent>>

    /** Refreshes calendar metadata and raw recurrence masters from Stalwart. */
    public suspend fun refresh(): AppResult<Unit>

    /** Creates an event or task and adds the server-assigned object to the cache. */
    public suspend fun createEvent(draft: CalendarEventDraft): AppResult<CalendarEvent>

    /** Updates [event] using the selected recurrence [scope]. */
    public suspend fun updateEvent(
        event: CalendarEvent,
        draft: CalendarEventDraft,
        scope: RecurrenceEditScope = RecurrenceEditScope.ALL,
    ): AppResult<Unit>

    /** Deletes [event] using the selected recurrence [scope]. */
    public suspend fun deleteEvent(
        event: CalendarEvent,
        scope: RecurrenceEditScope = RecurrenceEditScope.ALL,
    ): AppResult<Unit>

    /** Sends an invitation response for the participant represented by [participantId]. */
    public suspend fun rsvp(
        event: CalendarEvent,
        participantId: String,
        status: CalendarParticipationStatus,
    ): AppResult<Unit>

    /** Imports one uploaded iCalendar document into [calendar]. */
    public suspend fun importIcs(bytes: ByteArray, calendar: CalendarKey): AppResult<Int>
}
