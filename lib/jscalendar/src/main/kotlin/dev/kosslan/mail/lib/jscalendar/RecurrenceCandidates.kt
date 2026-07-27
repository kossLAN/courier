package dev.kosslan.mail.lib.jscalendar

import java.time.LocalDateTime
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

internal fun recurrenceCandidates(
    start: LocalDateTime,
    rule: RecurrenceRule,
): Sequence<LocalDateTime> = sequence {
    yield(start)
    for (period in 0 until MAX_RECURRENCE_PERIODS) {
        candidatesForPeriod(start, rule, period.toLong())
            .asSequence()
            .filter { it != start }
            .forEach { yield(it) }
    }
}

private fun candidatesForPeriod(
    start: LocalDateTime,
    rule: RecurrenceRule,
    period: Long,
): List<LocalDateTime> {
    val interval = rule.interval.coerceAtLeast(1).toLong()
    val candidates =
        when (rule.frequency) {
            "yearly" -> yearlyCandidates(start, rule, period * interval)
            "monthly" -> monthlyCandidates(start, rule, period * interval)
            "weekly" -> weeklyCandidates(start, rule, period * interval)
            "hourly" -> listOf(start.plusHours(period * interval))
            "minutely" -> listOf(start.plusMinutes(period * interval))
            "secondly" -> listOf(start.plusSeconds(period * interval))
            else -> listOf(start.plusDays(period * interval))
        }
    val matching = candidates.filter { matchesByX(it, rule) }.distinct().sorted()
    return applyBySetPosition(matching, rule.bySetPosition)
}

private fun weeklyCandidates(
    start: LocalDateTime,
    rule: RecurrenceRule,
    weeks: Long,
): List<LocalDateTime> {
    val anchor = start.plusWeeks(weeks)
    val days = rule.byDay.ifEmpty { listOf(RecurrenceDay(start.dayOfWeek.wireValue)) }
    return days.mapNotNull { selector ->
        val target = DAY_OF_WEEK[selector.day] ?: return@mapNotNull null
        val offset = (target.value - anchor.dayOfWeek.value + DAYS_PER_WEEK) % DAYS_PER_WEEK
        anchor.plusDays(offset.toLong())
    }
}

private fun monthlyCandidates(
    start: LocalDateTime,
    rule: RecurrenceRule,
    months: Long,
): List<LocalDateTime> {
    val month = YearMonth.from(start).plusMonths(months)
    return when {
        rule.byDay.isNotEmpty() ->
            expandByDayInMonth(month, rule.byDay, start)

        rule.byMonthDay.isNotEmpty() ->
            rule.byMonthDay.mapNotNull { day -> month.resolve(day, start) }

        else -> listOfNotNull(month.resolve(start.dayOfMonth, start))
    }
}

private fun yearlyCandidates(
    start: LocalDateTime,
    rule: RecurrenceRule,
    years: Long,
): List<LocalDateTime> {
    val year = start.year + years.toInt()
    val months =
        rule.byMonth
            .mapNotNull(::parseMonth)
            .ifEmpty { listOf(start.monthValue) }
    return when {
        rule.byWeekNo.isNotEmpty() ->
            rule.byWeekNo
                .flatMap { week -> datesInIsoWeek(year, week) }
                .map { it.atTime(start.toLocalTime()) }

        rule.byYearDay.isNotEmpty() ->
            rule.byYearDay.mapNotNull { day -> resolveYearDay(year, day, start) }

        rule.byDay.isNotEmpty() ->
            months.flatMap { month ->
                expandByDayInMonth(YearMonth.of(year, month), rule.byDay, start)
            }

        rule.byMonthDay.isNotEmpty() ->
            months.flatMap { month ->
                rule.byMonthDay.mapNotNull { day ->
                    YearMonth.of(year, month).resolve(day, start)
                }
            }

        else ->
            months.mapNotNull { month ->
                YearMonth.of(year, month).resolve(start.dayOfMonth, start)
            }
    }
}

private fun expandByDayInMonth(
    month: YearMonth,
    selectors: List<RecurrenceDay>,
    start: LocalDateTime,
): List<LocalDateTime> = selectors.flatMap { selector ->
    val day = DAY_OF_WEEK[selector.day] ?: return@flatMap emptyList()
    val nth = selector.nthOfPeriod
    if (nth != null && nth != 0) {
        listOfNotNull(month.nthWeekday(day, nth)?.atTime(start.toLocalTime()))
    } else {
        val first = month.atDay(1).with(TemporalAdjusters.nextOrSame(day))
        generateSequence(first) { it.plusWeeks(1) }
            .takeWhile { it.month == month.month }
            .map { it.atTime(start.toLocalTime()) }
            .toList()
    }
}

private const val MAX_RECURRENCE_PERIODS: Int = 100_000
