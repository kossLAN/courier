package dev.kosslan.mail.feature.calendar.editor

import dev.kosslan.mail.feature.calendar.CalendarEditorUiState
import dev.kosslan.mail.feature.calendar.MINUTES_PER_DAY
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

internal fun CalendarEditorUiState.parsedStartDate(): LocalDate? =
    runCatching { LocalDate.parse(startDate) }.getOrNull()

internal fun CalendarEditorUiState.parsedStartTime(): LocalTime? =
    runCatching { LocalTime.parse(startTime) }.getOrNull()

// The M3 pickers are the only writers of the schedule fields, so a parse
// failure is a programming error, not a user-input state.
internal fun CalendarEditorUiState.checkedStartDate(): LocalDate =
    checkNotNull(parsedStartDate()) { "Editor start date is not ISO: $startDate" }

internal fun CalendarEditorUiState.checkedStartTime(): LocalTime =
    checkNotNull(parsedStartTime()) { "Editor start time is not ISO: $startTime" }

internal fun CalendarEditorUiState.checkedEnd(): LocalDateTime =
    checkNotNull(parsedEnd()) { "Editor duration is not numeric: $durationMinutes" }

/** The editor's derived end, or null while the start fields fail to parse. */
internal fun CalendarEditorUiState.parsedEnd(): LocalDateTime? {
    val start = parsedStartDate()
    val time = if (isAllDay) LocalTime.MIDNIGHT else parsedStartTime()
    val minutes = durationMinutes.toLongOrNull()
    return if (start == null || time == null || minutes == null) {
        null
    } else {
        LocalDateTime.of(start, time).plusMinutes(minutes)
    }
}

/**
 * All-day events must span whole days, and the editor hides the Ends row
 * while all-day is on, so enabling it rounds the duration up to a whole
 * multiple of a day; disabling restores the timed one-hour default.
 */
internal fun CalendarEditorUiState.withAllDay(allDay: Boolean): CalendarEditorUiState {
    if (allDay == isAllDay) return this
    val minutes = durationMinutes.toLongOrNull() ?: MINUTES_PER_DAY
    val adjusted =
        if (allDay) {
            ((minutes + MINUTES_PER_DAY - 1) / MINUTES_PER_DAY)
                .coerceAtLeast(1) * MINUTES_PER_DAY
        } else {
            DEFAULT_TIMED_DURATION_MINUTES
        }
    return copy(isAllDay = allDay, durationMinutes = adjusted.toString())
}

/**
 * Minutes from the editor's start to [endTime] on the currently chosen end
 * date, so picking a time on a multi-day event keeps its day span. An end
 * that would not follow the start rolls to the next day.
 */
internal fun CalendarEditorUiState.durationForEndTime(endTime: LocalTime): Long? {
    val startDate = parsedStartDate()
    val startTime = parsedStartTime()
    if (startDate == null || startTime == null) return null
    val start = LocalDateTime.of(startDate, startTime)
    val end = LocalDateTime.of(parsedEnd()?.toLocalDate() ?: startDate, endTime)
    val rolled = if (end.isAfter(start)) end else end.plusDays(1)
    return Duration.between(start, rolled).toMinutes()
}

private const val DEFAULT_TIMED_DURATION_MINUTES: Long = 60
