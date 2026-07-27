package dev.kosslan.mail.feature.calendar.editor

import dev.kosslan.mail.core.model.CalendarEvent
import dev.kosslan.mail.core.model.CalendarRecurrenceDay
import dev.kosslan.mail.core.model.CalendarRecurrenceFrequency
import dev.kosslan.mail.core.model.CalendarRecurrenceRule
import dev.kosslan.mail.feature.calendar.CalendarEditorUiState
import dev.kosslan.mail.feature.calendar.CalendarMonthlyMode
import dev.kosslan.mail.feature.calendar.CalendarRecurrenceEnd
import dev.kosslan.mail.feature.calendar.DAYS_PER_WEEK
import dev.kosslan.mail.feature.calendar.DEFAULT_RECURRENCE_COUNT
import dev.kosslan.mail.feature.calendar.MONTHS_PER_YEAR
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

internal fun CalendarEditorUiState.recurrence(start: LocalDateTime): CalendarRecurrenceRule? {
    val frequency = recurrenceFrequency ?: return null
    val selectedDays = recurrenceWeekDays.ifEmpty { setOf(start.dayOfWeek.wireValue()) }
    val daySelectors =
        when {
            frequency == CalendarRecurrenceFrequency.WEEKLY ->
                selectedDays.map(::CalendarRecurrenceDay)

            frequency in monthlyFrequencies &&
                recurrenceMonthlyMode == CalendarMonthlyMode.NTH ->
                listOf(
                    CalendarRecurrenceDay(
                        recurrenceNthDay,
                        recurrenceNth.toInt(),
                    ),
                )

            else -> emptyList()
        }
    return CalendarRecurrenceRule(
        frequency = frequency,
        interval = recurrenceInterval.toInt(),
        count =
            recurrenceCount
                .toIntOrNull()
                ?.takeIf { recurrenceEnd == CalendarRecurrenceEnd.AFTER },
        until =
            recurrenceUntilDate
                .takeIf { recurrenceEnd == CalendarRecurrenceEnd.ON }
                ?.let(LocalDate::parse)
                ?.atTime(LocalTime.MAX.withNano(0)),
        weekDays =
            if (frequency == CalendarRecurrenceFrequency.WEEKLY) selectedDays else emptySet(),
        daySelectors = daySelectors,
        months =
            recurrenceMonth
                .takeIf { frequency == CalendarRecurrenceFrequency.YEARLY }
                ?.let(::setOf)
                .orEmpty(),
        monthDays =
            recurrenceMonthDay
                .toIntOrNull()
                ?.takeIf {
                    frequency in monthlyFrequencies &&
                        recurrenceMonthlyMode == CalendarMonthlyMode.DAY
                }?.let(::setOf)
                .orEmpty(),
    )
}

internal fun CalendarEditorUiState.validRecurrence(): Boolean {
    val frequency = recurrenceFrequency
    val intervalValid = recurrenceInterval.toIntOrNull()?.let { it > 0 } == true
    return frequency == null ||
        (
            intervalValid &&
                validRecurrencePattern(frequency) &&
                validRecurrenceMonth(frequency) &&
                validRecurrenceEnd()
            )
}

internal fun CalendarEvent.recurrenceEditorInitial(): RecurrenceEditorInitial {
    val rule = recurrence
    val selectors = rule?.daySelectors.orEmpty()
    val nthSelector = selectors.singleOrNull()
    val nth = nthSelector?.nthOfPeriod ?: rule?.setPositions?.singleOrNull()
    val days =
        selectors.mapTo(mutableSetOf(), CalendarRecurrenceDay::day)
            .ifEmpty { rule?.weekDays.orEmpty() }
            .ifEmpty { setOf(localStart.dayOfWeek.wireValue()) }
    return RecurrenceEditorInitial(
        weekDays = days,
        monthlyMode = if (nth == null) CalendarMonthlyMode.DAY else CalendarMonthlyMode.NTH,
        monthDay =
            rule
                ?.monthDays
                ?.firstOrNull()
                ?.takeIf { it in 1..MAX_MONTH_DAY }
                ?.toString()
                ?: localStart.dayOfMonth.toString(),
        nth =
            nth
                ?.takeIf { it in VALID_NTH_VALUES }
                ?.toString()
                ?: ((localStart.dayOfMonth - 1) / DAYS_PER_WEEK + 1)
                    .coerceAtMost(MAX_POSITIVE_NTH)
                    .toString(),
        nthDay =
            nthSelector
                ?.day
                ?.takeIf { it in RECURRENCE_WEEK_DAYS }
                ?: localStart.dayOfWeek.wireValue(),
        month =
            rule
                ?.months
                ?.firstOrNull()
                ?.toIntOrNull()
                ?.takeIf { it in 1..MONTHS_PER_YEAR }
                ?.toString()
                ?: localStart.monthValue.toString(),
        end =
            when {
                rule?.count != null -> CalendarRecurrenceEnd.AFTER
                rule?.until != null -> CalendarRecurrenceEnd.ON
                else -> CalendarRecurrenceEnd.NEVER
            },
        untilDate =
            rule?.until?.toLocalDate()?.toString()
                ?: localStart.plusYears(1).toLocalDate().toString(),
        count = rule?.count?.toString() ?: DEFAULT_RECURRENCE_COUNT,
    )
}

private fun CalendarEditorUiState.validRecurrenceEnd(): Boolean = when (recurrenceEnd) {
    CalendarRecurrenceEnd.NEVER -> true

    CalendarRecurrenceEnd.ON ->
        runCatching { LocalDate.parse(recurrenceUntilDate) }.isSuccess

    CalendarRecurrenceEnd.AFTER ->
        recurrenceCount.toIntOrNull()?.let { it > 0 } == true
}

private fun CalendarEditorUiState.validRecurrencePattern(
    frequency: CalendarRecurrenceFrequency,
): Boolean = when {
    frequency == CalendarRecurrenceFrequency.WEEKLY -> true

    frequency in monthlyFrequencies &&
        recurrenceMonthlyMode == CalendarMonthlyMode.DAY ->
        recurrenceMonthDay.toIntOrNull()?.let { it in 1..MAX_MONTH_DAY } == true

    frequency in monthlyFrequencies ->
        recurrenceNth.toIntOrNull()?.let { it in VALID_NTH_VALUES } == true &&
            recurrenceNthDay in RECURRENCE_WEEK_DAYS

    else -> true
}

private fun CalendarEditorUiState.validRecurrenceMonth(
    frequency: CalendarRecurrenceFrequency,
): Boolean = frequency != CalendarRecurrenceFrequency.YEARLY ||
    recurrenceMonth.toIntOrNull()?.let { it in 1..MONTHS_PER_YEAR } == true

internal fun DayOfWeek.wireValue(): String = name.take(2).lowercase()

internal data class RecurrenceEditorInitial(
    val weekDays: Set<String>,
    val monthlyMode: CalendarMonthlyMode,
    val monthDay: String,
    val nth: String,
    val nthDay: String,
    val month: String,
    val end: CalendarRecurrenceEnd,
    val untilDate: String,
    val count: String,
)

internal const val MAX_POSITIVE_NTH: Int = 4
private val monthlyFrequencies: Set<CalendarRecurrenceFrequency> =
    setOf(CalendarRecurrenceFrequency.MONTHLY, CalendarRecurrenceFrequency.YEARLY)

/** Wire vocabulary derived from the single [WEEK_DAYS] source of truth. */
private val RECURRENCE_WEEK_DAYS: Set<String> =
    WEEK_DAYS.mapTo(mutableSetOf()) { it.wireValue }
private val VALID_NTH_VALUES: Set<Int> = setOf(1, 2, 3, 4, -1)
private const val MAX_MONTH_DAY: Int = 31
