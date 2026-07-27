package dev.kosslan.mail.lib.jscalendar

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Year
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields

internal fun YearMonth.resolve(day: Int, start: LocalDateTime): LocalDateTime? {
    val resolved = if (day > 0) day else lengthOfMonth() + 1 + day
    return resolved
        .takeIf { it in 1..lengthOfMonth() }
        ?.let(::atDay)
        ?.atTime(start.toLocalTime())
}

internal fun YearMonth.nthWeekday(day: DayOfWeek, nth: Int): LocalDate? {
    if (nth > 0) {
        val first = atDay(1).with(TemporalAdjusters.nextOrSame(day))
        return first.plusWeeks((nth - 1).toLong()).takeIf { it.month == month }
    }
    val last = atEndOfMonth().with(TemporalAdjusters.previousOrSame(day))
    return last.plusWeeks((nth + 1).toLong()).takeIf { it.month == month }
}

internal fun LocalDate.nthWeekdayInMonth(sign: Int): Int = if (sign > 0) {
    (dayOfMonth - 1) / DAYS_PER_WEEK + 1
} else {
    -((lengthOfMonth() - dayOfMonth) / DAYS_PER_WEEK + 1)
}

internal fun LocalDate.nthWeekdayInYear(sign: Int): Int {
    val first = withDayOfYear(1).with(TemporalAdjusters.nextOrSame(dayOfWeek))
    val last = withDayOfYear(lengthOfYear()).with(TemporalAdjusters.previousOrSame(dayOfWeek))
    return if (sign > 0) {
        (dayOfYear - first.dayOfYear) / DAYS_PER_WEEK + 1
    } else {
        -((last.dayOfYear - dayOfYear) / DAYS_PER_WEEK + 1)
    }
}

internal fun resolveYearDay(year: Int, day: Int, start: LocalDateTime): LocalDateTime? {
    val days = Year.of(year).length()
    val resolved = if (day > 0) day else days + 1 + day
    return resolved
        .takeIf { it in 1..days }
        ?.let { LocalDate.ofYearDay(year, it).atTime(start.toLocalTime()) }
}

internal fun datesInIsoWeek(year: Int, week: Int): List<LocalDate> {
    val weeks = isoWeeksInYear(year)
    val resolved = if (week > 0) week else weeks + 1 + week
    if (resolved !in 1..weeks) return emptyList()
    val weekOneMonday =
        LocalDate
            .of(year, FIRST_MONTH, ISO_WEEK_REFERENCE_DAY)
            .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    return List(DAYS_PER_WEEK) { day ->
        weekOneMonday.plusWeeks((resolved - 1).toLong()).plusDays(day.toLong())
    }
}

internal fun isoWeeksInYear(year: Int): Int = LocalDate
    .of(year, LAST_MONTH, ISO_LAST_WEEK_REFERENCE_DAY)
    .get(WeekFields.ISO.weekOfWeekBasedYear())

internal fun parseMonth(value: String): Int? =
    value.removeSuffix("L").toIntOrNull()?.takeIf { it in 1..LAST_MONTH }

internal val DayOfWeek.wireValue: String
    get() = name.take(2).lowercase()

internal val DAY_OF_WEEK: Map<String, DayOfWeek> =
    DayOfWeek.entries.associateBy { it.wireValue }
internal const val DAYS_PER_WEEK: Int = 7
private const val FIRST_MONTH: Int = 1
private const val LAST_MONTH: Int = 12
private const val ISO_WEEK_REFERENCE_DAY: Int = 4
private const val ISO_LAST_WEEK_REFERENCE_DAY: Int = 28
