package dev.kosslan.mail.core.data.calendar

import dev.kosslan.mail.core.database.StoredCalendarEvent
import dev.kosslan.mail.lib.jscalendar.expandRecurringEvents
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

internal fun StoredCalendarEvent.occurrencesBefore(occurrenceStart: LocalDateTime): Int {
    val recurrenceMaster =
        toLibEvent().copy(
            recurrenceOverrides = emptyMap(),
            excludedRecurrenceRules = emptyList(),
        )
    return expandRecurringEvents(
        events = listOf(recurrenceMaster),
        rangeStart = start,
        rangeEnd = occurrenceStart.plusSeconds(1).format(RECURRENCE_DATE_TIME),
    ).count { event ->
        LocalDateTime.parse(event.start) < occurrenceStart
    }
}

internal fun String.toLocalDateTimeOrNull(): LocalDateTime? =
    runCatching(LocalDateTime::parse).getOrNull()

private val RECURRENCE_DATE_TIME: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")
