package dev.kosslan.mail.lib.jscalendar

import java.time.DateTimeException
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Expands raw mutable series into virtual occurrences inside `[rangeStart, rangeEnd)`.
 *
 * Synthetic ids are for rendering only; [CalendarEvent.originalId] retains the
 * server event id required by mutations.
 */
public fun expandRecurringEvents(
    events: List<CalendarEvent>,
    rangeStart: String,
    rangeEnd: String,
): List<CalendarEvent> {
    val start = parseLocalDateTime(rangeStart)
    val end = parseLocalDateTime(rangeEnd)
    val recurringUids =
        events
            .filter { it.recurrenceRules.isNotEmpty() && it.recurrenceId == null }
            .mapTo(mutableSetOf(), CalendarEvent::uid)
    return events.flatMap { event ->
        when {
            event.recurrenceId != null && event.uid in recurringUids -> emptyList()
            event.recurrenceRules.isEmpty() -> listOf(event)
            else -> expandEvent(event, start, end)
        }
    }
}

private fun expandEvent(
    master: CalendarEvent,
    rangeStart: LocalDateTime,
    rangeEnd: LocalDateTime,
): List<CalendarEvent> {
    val eventStart =
        try {
            parseLocalDateTime(master.start)
        } catch (_: DateTimeException) {
            return emptyList()
        }
    val excluded =
        master.excludedRecurrenceRules
            .flatMap { rule ->
                generateDates(eventStart, rule, rangeStart, rangeEnd, includeStart = false)
            }.toSet()
    val seen = mutableSetOf<LocalDateTime>()
    val occurrences = mutableListOf<CalendarEvent>()
    master.recurrenceRules.forEach { rule ->
        generateDates(eventStart, rule, rangeStart, rangeEnd).forEach { date ->
            if (date in excluded || !seen.add(date)) return@forEach
            val recurrenceId = date.format(LOCAL_DATE_TIME_FORMAT)
            val override = master.recurrenceOverrides[recurrenceId]
            if (override?.excluded == true) return@forEach
            occurrences += createOccurrence(master, date, recurrenceId, override)
        }
    }
    master.recurrenceOverrides.forEach { (recurrenceId, override) ->
        if (override.excluded) return@forEach
        val date =
            try {
                parseLocalDateTime(recurrenceId)
            } catch (_: DateTimeException) {
                return@forEach
            }
        if (date < rangeStart || date >= rangeEnd || !seen.add(date)) return@forEach
        occurrences += createOccurrence(master, date, recurrenceId, override)
    }
    return occurrences.sortedBy(CalendarEvent::start)
}

private fun generateDates(
    eventStart: LocalDateTime,
    rule: RecurrenceRule,
    rangeStart: LocalDateTime,
    rangeEnd: LocalDateTime,
    includeStart: Boolean = true,
): List<LocalDateTime> {
    val candidates = recurrenceCandidates(eventStart, rule)
    val until = rule.until?.let(::parseLocalDateTime)
    val count = rule.count ?: MAX_GENERATED_OCCURRENCES
    return candidates
        .take(MAX_GENERATED_OCCURRENCES)
        .filter { it >= eventStart }
        .filter { includeStart || it != eventStart }
        .takeWhile { until == null || it <= until }
        .take(count)
        .takeWhile { it < rangeEnd }
        .filter { it >= rangeStart }
        .toList()
}

private fun createOccurrence(
    master: CalendarEvent,
    date: LocalDateTime,
    recurrenceId: String,
    override: RecurrenceOverride?,
): CalendarEvent {
    val effectiveDate = override?.start?.let(::parseLocalDateTime) ?: date
    val effectiveMaster =
        master.copy(
            timeZone = override?.timeZone ?: master.timeZone,
            showWithoutTime = override?.showWithoutTime ?: master.showWithoutTime,
        )
    val utcStart = occurrenceInstant(effectiveMaster, effectiveDate)
    val elapsedDuration = master.utcElapsedDuration()
    return master.copy(
        id = "${master.id}:$recurrenceId",
        originalId = master.originalId ?: master.id,
        title = override?.title ?: master.title,
        start = effectiveDate.format(LOCAL_DATE_TIME_FORMAT),
        duration = override?.duration ?: master.duration,
        timeZone = effectiveMaster.timeZone,
        showWithoutTime = effectiveMaster.showWithoutTime,
        utcStart = override?.utcStart ?: utcStart?.let(INSTANT_MILLIS_FORMAT::format),
        utcEnd =
            override?.utcEnd
                ?: utcStart
                    ?.let { start -> elapsedDuration?.let(start::plus) }
                    ?.let(INSTANT_MILLIS_FORMAT::format),
        recurrenceId = recurrenceId,
    )
}

private fun occurrenceInstant(master: CalendarEvent, date: LocalDateTime): Instant? {
    val zoned = master.timeZone?.let { zonedOccurrenceInstant(date, it) }
    return zoned ?: fixedOffsetOccurrenceInstant(master, date)
}

private fun zonedOccurrenceInstant(date: LocalDateTime, zoneName: String): Instant? = try {
    date.atZone(ZoneId.of(zoneName)).toInstant()
} catch (_: DateTimeException) {
    null
}

private fun fixedOffsetOccurrenceInstant(master: CalendarEvent, date: LocalDateTime): Instant? {
    val masterUtc = parseInstant(master.utcStart)
    val masterLocal =
        runCatching { parseLocalDateTime(master.start).toInstant(ZoneOffset.UTC) }.getOrNull()
    return if (masterUtc == null || masterLocal == null) {
        null
    } else {
        val fixedOffset = Duration.between(masterLocal, masterUtc)
        date.toInstant(ZoneOffset.UTC).plus(fixedOffset)
    }
}

private fun CalendarEvent.utcElapsedDuration(): Duration? = parseInstant(utcStart)?.let { start ->
    parseInstant(utcEnd)?.let { end -> Duration.between(start, end) }
}

private fun parseInstant(value: String?): Instant? = try {
    value?.let(Instant::parse)
} catch (_: DateTimeException) {
    null
}

private val LOCAL_DATE_TIME_FORMAT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")
private val INSTANT_MILLIS_FORMAT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC)
private const val MAX_GENERATED_OCCURRENCES: Int = 100_000
