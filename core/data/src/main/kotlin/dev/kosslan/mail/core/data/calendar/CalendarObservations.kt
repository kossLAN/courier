package dev.kosslan.mail.core.data.calendar

import dev.kosslan.mail.core.model.Calendar
import dev.kosslan.mail.core.model.CalendarEvent
import dev.kosslan.mail.core.model.CalendarKey
import dev.kosslan.mail.core.model.CalendarRange
import dev.kosslan.mail.lib.jscalendar.eventTimeRange
import dev.kosslan.mail.lib.jscalendar.expandRecurringEvents
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal fun CalendarStorage.observeDomainCalendars(
    localAccountId: String,
    primaryAccountId: String,
): Flow<List<Calendar>> = observeCalendars().map { calendars ->
    calendars.map { it.toDomain(localAccountId, primaryAccountId) }
}

internal fun CalendarStorage.observeDomainEvents(
    range: CalendarRange,
    visibleCalendars: Set<CalendarKey>,
    localAccountId: String,
    deviceZone: ZoneId,
    currentUserEmails: Set<String>,
): Flow<List<CalendarEvent>> = observeEvents().map { storedEvents ->
    storedEvents
        .serverEvents(
            range = range,
            visibleCalendars = visibleCalendars,
            localAccountId = localAccountId,
            deviceZone = deviceZone,
            currentUserEmails = currentUserEmails,
        ).sortedWith(calendarEventOrder)
}

/**
 * Stable order shared by one account's cache and the unified calendar, so
 * merging accounts cannot reshuffle events that start at the same instant.
 */
internal val calendarEventOrder: Comparator<CalendarEvent> =
    compareBy(CalendarEvent::startInstant).thenBy { event -> event.key.toString() }

private fun List<dev.kosslan.mail.core.database.StoredCalendarEvent>.serverEvents(
    range: CalendarRange,
    visibleCalendars: Set<CalendarKey>,
    localAccountId: String,
    deviceZone: ZoneId,
    currentUserEmails: Set<String>,
): List<CalendarEvent> = filter { stored ->
    visibleCalendars.isEmpty() ||
        stored.calendarIds.any { id ->
            CalendarKey(localAccountId, stored.accountId, id) in visibleCalendars
        }
}.flatMap { stored ->
    expandRecurringEvents(
        events = listOf(stored.toLibEvent()),
        rangeStart = range.start.toString(),
        rangeEnd = range.endExclusive.toString(),
    ).map { event -> event to stored }
}.filter { (event, _) ->
    val time = eventTimeRange(event, deviceZone)
    time.end.toLocalDateTime() > range.start &&
        time.start.toLocalDateTime() < range.endExclusive
}.map { (event, stored) ->
    event.toDomain(stored, localAccountId, deviceZone, currentUserEmails)
}
