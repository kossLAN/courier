package dev.kosslan.mail.lib.jscalendar

import java.time.DateTimeException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** User-selected clock format. */
public enum class TimeFormat {
    /** Twelve-hour clock with an AM/PM marker. */
    TWELVE_HOUR,

    /** Twenty-four-hour clock. */
    TWENTY_FOUR_HOUR,
}

/** Parses the supported ISO-8601 duration subset to milliseconds, returning zero if malformed. */
public fun parseDuration(iso: String?): Long = try {
    iso?.let(Duration::parse)?.toMillis() ?: 0L
} catch (_: DateTimeException) {
    0L
}

/** Parses a floating JSCalendar local date-time without applying a zone conversion. */
public fun parseLocalDateTime(iso: String): LocalDateTime = LocalDateTime.parse(iso)

/** Returns the event start in [deviceZone], preferring a valid UTC start for timed events. */
public fun getEventStartDate(
    event: CalendarEvent,
    deviceZone: ZoneId = ZoneId.systemDefault(),
): ZonedDateTime {
    if (!event.showWithoutTime) {
        parseInstant(event.utcStart)?.let { return it.atZone(deviceZone) }
    }
    return parseLocalDateTime(event.start).atZone(deviceZone)
}

/** Returns the event end in [deviceZone], falling back to start plus duration. */
public fun getEventEndDate(
    event: CalendarEvent,
    deviceZone: ZoneId = ZoneId.systemDefault(),
): ZonedDateTime {
    if (!event.showWithoutTime) {
        parseInstant(event.utcEnd)?.let { return it.atZone(deviceZone) }
    }
    return getEventStartDate(
        event,
        deviceZone,
    ).plusNanos(parseDuration(event.duration) * NANOS_PER_MILLI)
}

/** Resolved start, end, and all-day state for an event. */
public data class EventTimeRange(
    public val start: ZonedDateTime,
    public val end: ZonedDateTime,
    public val allDay: Boolean,
) {
    /** Exact elapsed duration between [start] and [end]. */
    public val durationMillis: Long
        get() = Duration.between(start.toInstant(), end.toInstant()).toMillis()
}

/** Resolves the display time range for [event]. */
public fun eventTimeRange(
    event: CalendarEvent,
    deviceZone: ZoneId = ZoneId.systemDefault(),
): EventTimeRange = EventTimeRange(
    start = getEventStartDate(event, deviceZone),
    end = getEventEndDate(event, deviceZone),
    allDay = event.showWithoutTime,
)

/** Returns events overlapping [day], treating event ends as exclusive. */
public fun eventsOnDay(
    events: List<CalendarEvent>,
    day: LocalDate,
    deviceZone: ZoneId = ZoneId.systemDefault(),
): List<CalendarEvent> {
    val dayStart = day.atStartOfDay(deviceZone)
    val nextDay = day.plusDays(1).atStartOfDay(deviceZone)
    return events.filter { event ->
        val range = eventTimeRange(event, deviceZone)
        range.end > dayStart && range.start < nextDay
    }
}

private fun parseInstant(value: String?): Instant? = try {
    value?.let(Instant::parse)
} catch (_: DateTimeException) {
    null
}

private const val NANOS_PER_MILLI = 1_000_000L
