package dev.kosslan.mail.feature.calendar

import dev.kosslan.mail.core.model.CalendarEvent
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Buckets each event onto every day its span covers, so multi-day events
 * appear on all covered days (month grid and day pager share this rule).
 */
internal fun eventsByDay(
    events: List<CalendarEvent>,
    days: List<LocalDate>,
    zone: ZoneId,
): Map<LocalDate, List<CalendarEvent>> = days.associateWith { date ->
    events
        .filter { it.coversDay(date, zone) }
        .sortedBy(CalendarEvent::startInstant)
}

/** True when any part of the event falls on [date]; all-day events use their floating dates. */
internal fun CalendarEvent.coversDay(date: LocalDate, zone: ZoneId): Boolean = if (isAllDay) {
    val start = localStart.toLocalDate()
    val days =
        ChronoUnit.DAYS
            .between(startInstant, endInstant)
            .coerceAtLeast(1)
    !date.isBefore(start) && date.isBefore(start.plusDays(days))
} else {
    val dayStart = date.atStartOfDay(zone).toInstant()
    val nextDay = date.plusDays(1).atStartOfDay(zone).toInstant()
    startInstant < nextDay && endInstant > dayStart
}
