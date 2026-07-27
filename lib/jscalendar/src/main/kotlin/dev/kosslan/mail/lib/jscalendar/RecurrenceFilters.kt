package dev.kosslan.mail.lib.jscalendar

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.WeekFields

internal fun matchesByX(dateTime: LocalDateTime, rule: RecurrenceRule): Boolean {
    val date = dateTime.toLocalDate()
    return matchesMonth(date, rule.byMonth) &&
        matchesWeekNumber(date, rule.byWeekNo) &&
        matchesYearDay(date, rule.byYearDay) &&
        matchesMonthDay(date, rule.byMonthDay) &&
        matchesDay(date, rule) &&
        (rule.byHour.isEmpty() || dateTime.hour in rule.byHour) &&
        (rule.byMinute.isEmpty() || dateTime.minute in rule.byMinute) &&
        (rule.bySecond.isEmpty() || dateTime.second in rule.bySecond)
}

internal fun applyBySetPosition(
    dates: List<LocalDateTime>,
    positions: List<Int>,
): List<LocalDateTime> {
    if (positions.isEmpty()) return dates
    return positions
        .mapNotNull { position ->
            val index = if (position > 0) position - 1 else dates.size + position
            dates.getOrNull(index)
        }.distinct()
        .sorted()
}

private fun matchesMonth(date: LocalDate, values: List<String>): Boolean =
    values.isEmpty() || date.monthValue in values.mapNotNull(::parseMonth)

private fun matchesWeekNumber(date: LocalDate, values: List<Int>): Boolean {
    if (values.isEmpty()) return true
    val week = date.get(WeekFields.ISO.weekOfWeekBasedYear())
    val weeks = isoWeeksInYear(date.get(WeekFields.ISO.weekBasedYear()))
    return values.any { value -> (if (value > 0) value else weeks + 1 + value) == week }
}

private fun matchesYearDay(date: LocalDate, values: List<Int>): Boolean {
    if (values.isEmpty()) return true
    val days = date.lengthOfYear()
    return values.any { value ->
        (if (value > 0) value else days + 1 + value) == date.dayOfYear
    }
}

private fun matchesMonthDay(date: LocalDate, values: List<Int>): Boolean {
    if (values.isEmpty()) return true
    val days = date.lengthOfMonth()
    return values.any { value ->
        (if (value > 0) value else days + 1 + value) == date.dayOfMonth
    }
}

private fun matchesDay(date: LocalDate, rule: RecurrenceRule): Boolean = rule.byDay.isEmpty() ||
    rule.byDay.any { selector ->
        DAY_OF_WEEK[selector.day] == date.dayOfWeek &&
            selector.matchesOrdinal(date, rule)
    }

private fun RecurrenceDay.matchesOrdinal(date: LocalDate, rule: RecurrenceRule): Boolean {
    val nth = nthOfPeriod ?: return true
    return when {
        rule.frequency == "monthly" || rule.byMonth.isNotEmpty() ->
            nth == date.nthWeekdayInMonth(nth)

        rule.frequency == "yearly" -> nth == date.nthWeekdayInYear(nth)

        else -> true
    }
}
