package dev.kosslan.mail.core.data.calendar

import dev.kosslan.mail.core.model.Calendar
import dev.kosslan.mail.core.model.CalendarEvent
import dev.kosslan.mail.core.model.CalendarEventKey
import dev.kosslan.mail.core.model.CalendarItemType
import dev.kosslan.mail.core.model.CalendarKey
import dev.kosslan.mail.core.model.CalendarRange
import dev.kosslan.mail.lib.jscalendar.BIRTHDAY_CALENDAR_COLOR
import dev.kosslan.mail.lib.jscalendar.BIRTHDAY_CALENDAR_ID
import dev.kosslan.mail.lib.jscalendar.BirthdayContact
import dev.kosslan.mail.lib.jscalendar.eventTimeRange
import dev.kosslan.mail.lib.jscalendar.expandRecurringEvents
import dev.kosslan.mail.lib.jscalendar.generateBirthdayEvents
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

internal fun CalendarStorage.observeDomainCalendars(
    primaryAccountId: String,
): Flow<List<Calendar>> = observeCalendars().map { calendars ->
    calendars.map { it.toDomain(primaryAccountId) } + birthdayCalendar(primaryAccountId)
}

internal fun CalendarStorage.observeDomainEvents(
    range: CalendarRange,
    visibleCalendars: Set<CalendarKey>,
    primaryAccountId: String,
    deviceZone: ZoneId,
    currentUserEmails: Set<String>,
    birthdayContactSource: BirthdayContactSource,
): Flow<List<CalendarEvent>> = combine(
    observeEvents(),
    birthdayContactSource.observe(),
) { storedEvents, birthdayContacts ->
    val events =
        storedEvents.serverEvents(range, visibleCalendars, deviceZone, currentUserEmails) +
            birthdayContacts.birthdayEvents(range, visibleCalendars, primaryAccountId, deviceZone)
    events.sortedWith(
        compareBy(CalendarEvent::startInstant).thenBy { event -> event.key.toString() },
    )
}

private fun List<dev.kosslan.mail.core.database.StoredCalendarEvent>.serverEvents(
    range: CalendarRange,
    visibleCalendars: Set<CalendarKey>,
    deviceZone: ZoneId,
    currentUserEmails: Set<String>,
): List<CalendarEvent> = filter { stored ->
    visibleCalendars.isEmpty() ||
        stored.calendarIds.any { id -> CalendarKey(stored.accountId, id) in visibleCalendars }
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
    event.toDomain(stored, deviceZone, currentUserEmails)
}

private fun List<BirthdayContact>.birthdayEvents(
    range: CalendarRange,
    visibleCalendars: Set<CalendarKey>,
    accountId: String,
    deviceZone: ZoneId,
): List<CalendarEvent> {
    val calendarKey = CalendarKey(accountId, BIRTHDAY_CALENDAR_ID)
    if (visibleCalendars.isNotEmpty() && calendarKey !in visibleCalendars) return emptyList()
    return generateBirthdayEvents(
        contacts = this,
        rangeStart = range.start.toLocalDate(),
        rangeEnd = range.endExclusive.minusNanos(1).toLocalDate(),
    ).map { event ->
        val time = eventTimeRange(event, deviceZone)
        CalendarEvent(
            key = CalendarEventKey(accountId, event.id),
            serverId = event.id,
            uid = event.uid.orEmpty(),
            calendarKeys = setOf(calendarKey),
            title = event.title,
            localStart = LocalDateTime.parse(event.start),
            startInstant = time.start.toInstant(),
            endInstant = time.end.toInstant(),
            isAllDay = true,
            isReadOnly = true,
            type = CalendarItemType.EVENT,
        )
    }
}

private fun birthdayCalendar(accountId: String): Calendar = Calendar(
    key = CalendarKey(accountId, BIRTHDAY_CALENDAR_ID),
    name = "Birthdays",
    color = BIRTHDAY_CALENDAR_COLOR,
    isBirthday = true,
)
