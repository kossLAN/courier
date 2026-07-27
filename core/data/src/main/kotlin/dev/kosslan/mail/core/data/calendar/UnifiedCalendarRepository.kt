package dev.kosslan.mail.core.data.calendar

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.model.Calendar
import dev.kosslan.mail.core.model.CalendarEvent
import dev.kosslan.mail.core.model.CalendarEventDraft
import dev.kosslan.mail.core.model.CalendarKey
import dev.kosslan.mail.core.model.CalendarParticipationStatus
import dev.kosslan.mail.core.model.CalendarRange
import dev.kosslan.mail.core.model.RecurrenceEditScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

/**
 * Every signed-in account's calendars presented as one calendar.
 *
 * Reads merge each account's cache; every write is routed back to the account
 * that owns the target calendar or event, so an event stays on the account it
 * was made on. Accounts whose server advertises no calendar support are simply
 * absent from [sources].
 */
internal class UnifiedCalendarRepository(
    private val sources: StateFlow<Map<String, CalendarRepository>>,
) : CalendarRepository {
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeCalendars(): Flow<List<Calendar>> = sources.flatMapLatest { repositories ->
        val observed = repositories.ordered().map { (_, repository) ->
            repository.observeCalendars()
        }
        if (observed.isEmpty()) {
            flowOf(emptyList())
        } else {
            combine(observed) { emissions -> emissions.flatMap { it } }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeEvents(
        range: CalendarRange,
        visibleCalendars: Set<CalendarKey>,
    ): Flow<List<CalendarEvent>> = sources.flatMapLatest { repositories ->
        val observed =
            repositories.ordered().mapNotNull { (accountId, repository) ->
                val visible =
                    visibleCalendars.filterTo(mutableSetOf()) { it.localAccountId == accountId }
                // An empty set means "every calendar" to one account's
                // repository, so an account whose calendars are all hidden
                // must be dropped rather than asked for an unfiltered timeline.
                if (visibleCalendars.isNotEmpty() && visible.isEmpty()) {
                    null
                } else {
                    repository.observeEvents(range, visible)
                }
            }
        if (observed.isEmpty()) {
            flowOf(emptyList())
        } else {
            combine(observed) { emissions ->
                emissions.flatMap { it }.sortedWith(calendarEventOrder)
            }
        }
    }

    override suspend fun refresh(): AppResult<Unit> {
        // Every account refreshes even after an earlier one fails; reporting
        // the first failure keeps one unreachable server from hiding the
        // accounts that did come back.
        val failure =
            sources.value.values
                .map { repository -> repository.refresh() }
                .filterIsInstance<AppResult.Failure>()
                .firstOrNull()
        return failure ?: AppResult.Success(Unit)
    }

    override suspend fun createEvent(draft: CalendarEventDraft): AppResult<CalendarEvent> =
        withOwner(draft.calendar.localAccountId) { it.createEvent(draft) }

    override suspend fun updateEvent(
        event: CalendarEvent,
        draft: CalendarEventDraft,
        scope: RecurrenceEditScope,
    ): AppResult<Unit> {
        // CalendarEvent/set cannot move an event to another account, so an edit
        // that retargets one is rejected here instead of being written back to
        // the calendar the event already sits on.
        if (draft.calendar.localAccountId != event.key.localAccountId) {
            return AppResult.Failure(
                AppError.Conflict("An event cannot move to another account's calendar"),
            )
        }
        return withOwner(event.key.localAccountId) { it.updateEvent(event, draft, scope) }
    }

    override suspend fun deleteEvent(
        event: CalendarEvent,
        scope: RecurrenceEditScope,
    ): AppResult<Unit> = withOwner(event.key.localAccountId) { it.deleteEvent(event, scope) }

    override suspend fun rsvp(
        event: CalendarEvent,
        participantId: String,
        status: CalendarParticipationStatus,
    ): AppResult<Unit> =
        withOwner(event.key.localAccountId) { it.rsvp(event, participantId, status) }

    override suspend fun importIcs(bytes: ByteArray, calendar: CalendarKey): AppResult<Int> =
        withOwner(calendar.localAccountId) { it.importIcs(bytes, calendar) }

    private suspend fun <Value> withOwner(
        localAccountId: String,
        block: suspend (CalendarRepository) -> AppResult<Value>,
    ): AppResult<Value> {
        val owner =
            sources.value[localAccountId]
                ?: return AppResult.Failure(
                    AppError.Authentication("Account session is not connected"),
                )
        return block(owner)
    }
}

/**
 * Account order for the merged flows. Account ids are opaque, so sorting them
 * only buys determinism: the same accounts always combine in the same order.
 */
private fun Map<String, CalendarRepository>.ordered(): List<Pair<String, CalendarRepository>> =
    entries.sortedBy { it.key }.map { it.key to it.value }
