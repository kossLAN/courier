package dev.kosslan.mail.lib.jscalendar

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Returns the localized weekday name for [day]. */
public fun weekdayName(
    day: String,
    short: Boolean = false,
    locale: Locale = Locale.getDefault(),
): String {
    val dayOfWeek = SUMMARY_DAY_OF_WEEK[day] ?: DayOfWeek.MONDAY
    return dayOfWeek.getDisplayName(if (short) TextStyle.SHORT else TextStyle.FULL, locale)
}

/** Returns the localized name of a one-based [month]. */
public fun monthName(month: Int, locale: Locale = Locale.getDefault()): String = Month
    .of(month.coerceIn(1, SUMMARY_MONTHS_PER_YEAR))
    .getDisplayName(TextStyle.FULL, locale)

/** Returns the English ordinal label used by the source recurrence editor. */
public fun nthLabel(nth: Int): String = NTH_LABELS[nth] ?: nth.toString()

/** Capitalizes the first character without changing the remainder. */
public fun capitalize(value: String): String =
    value.replaceFirstChar { character -> character.uppercase() }

/**
 * Builds the source app's English recurrence summary.
 *
 * Presentation code may localize this structure instead of displaying the
 * returned source-compatible text directly.
 */
public fun buildRecurrenceSummary(
    rule: RecurrenceRule,
    locale: Locale = Locale.getDefault(),
): String? {
    val frequency =
        EditorFrequency.entries.firstOrNull { it.wireValue == rule.frequency } ?: return null
    val interval = rule.interval.coerceAtLeast(1)
    val parts = mutableListOf(frequency.summaryBase(interval))
    rule.weeklySummary(locale)?.let(parts::add)
    rule.monthlyOrYearlySummary(locale)?.let(parts::add)
    return parts.joinToString(" ").withRecurrenceEnd(rule, locale)
}

private fun EditorFrequency.summaryBase(interval: Int): String = if (interval == 1) {
    name.lowercase().replaceFirstChar(Char::uppercase)
} else {
    val unit =
        when (this) {
            EditorFrequency.DAILY -> "days"
            EditorFrequency.WEEKLY -> "weeks"
            EditorFrequency.MONTHLY -> "months"
            EditorFrequency.YEARLY -> "years"
        }
    "Every $interval $unit"
}

private fun RecurrenceRule.weeklySummary(locale: Locale): String? {
    if (frequency != "weekly" || byDay.isEmpty()) return null
    val days =
        byDay
            .filter { it.day in editorWeekDays }
            .sortedBy { editorWeekDays.indexOf(it.day) }
            .joinToString { weekdayName(it.day, short = true, locale = locale) }
    return days.takeIf(String::isNotEmpty)?.let { "on $it" }
}

private fun RecurrenceRule.monthlyOrYearlySummary(locale: Locale): String? {
    if (frequency !in setOf("monthly", "yearly")) return null
    val parts = mutableListOf<String>()
    if (frequency == "yearly") {
        byMonth
            .firstOrNull()
            ?.toIntOrNull()
            ?.takeIf { it in 1..SUMMARY_MONTHS_PER_YEAR }
            ?.let { parts += "in ${monthName(it, locale)}" }
    }
    getNthDay(this)?.let {
        parts +=
            "on the ${nthLabel(it.nth)} ${weekdayName(it.day, locale = locale)}"
    }
        ?: byMonthDay.firstOrNull()?.let { parts += "on day $it" }
    return parts.takeIf(List<String>::isNotEmpty)?.joinToString(" ")
}

private fun String.withRecurrenceEnd(rule: RecurrenceRule, locale: Locale): String = when {
    rule.count != null ->
        "$this · ${rule.count} ${if (rule.count == 1) "occurrence" else "occurrences"}"

    rule.until.summaryDate() != null -> {
        val date = LocalDate.parse(checkNotNull(rule.until.summaryDate()))
        "$this · until ${date.format(DateTimeFormatter.ofPattern("MMM d, uuuu", locale))}"
    }

    else -> this
}

private fun String?.summaryDate(): String? = this
    ?.take(SUMMARY_DATE_LENGTH)
    ?.let { value -> runCatching { LocalDate.parse(value) }.getOrNull()?.toString() }

private val SUMMARY_DAY_OF_WEEK: Map<String, DayOfWeek> =
    DayOfWeek.entries.associateBy { it.editorWireValue }
private val NTH_LABELS: Map<Int, String> =
    mapOf(1 to "first", 2 to "second", 3 to "third", 4 to "fourth", -1 to "last")
private const val SUMMARY_MONTHS_PER_YEAR: Int = 12
private const val SUMMARY_DATE_LENGTH: Int = 10
