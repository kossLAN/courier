package dev.kosslan.mail.lib.jscalendar

import java.time.DayOfWeek
import java.time.LocalDateTime

/** Recurrence frequencies representable by the native custom editor. */
public enum class EditorFrequency(public val wireValue: String) {
    /** Daily recurrence. */
    DAILY("daily"),

    /** Weekly recurrence. */
    WEEKLY("weekly"),

    /** Monthly recurrence. */
    MONTHLY("monthly"),

    /** Yearly recurrence. */
    YEARLY("yearly"),
}

/** Monthly recurrence representation offered by the editor. */
public enum class MonthlyMode {
    /** Repeat on a numeric day of the month. */
    DAY,

    /** Repeat on an ordinal weekday such as the third Thursday. */
    NTH,
}

/** Termination mode offered by the custom recurrence editor. */
public enum class EndsMode {
    /** Repeat without an explicit end. */
    NEVER,

    /** Repeat through a date. */
    ON,

    /** Repeat for a fixed number of occurrences. */
    AFTER,
}

/** An ordinal JSCalendar weekday extracted from a recurrence rule. */
public data class NthDay(public val day: String, public val nth: Int)

/** Complete state edited by the custom recurrence controls. */
public data class RecurrenceEditorValue(
    public val frequency: EditorFrequency,
    public val interval: Int = 1,
    public val weekDays: List<String> = emptyList(),
    public val monthlyMode: MonthlyMode = MonthlyMode.DAY,
    public val monthDay: Int = 1,
    public val nth: Int = 1,
    public val nthDay: String = "mo",
    public val month: Int = 1,
    public val endsMode: EndsMode = EndsMode.NEVER,
    public val untilDate: String = "",
    public val count: Int = DEFAULT_EDITOR_COUNT,
)

/** JSCalendar weekday identifiers in Monday-first display order. */
public val editorWeekDays: List<String> =
    listOf("mo", "tu", "we", "th", "fr", "sa", "su")

/** Extracts an ordinal weekday from either supported JSCalendar encoding. */
public fun getNthDay(rule: RecurrenceRule): NthDay? {
    val day = rule.byDay.singleOrNull() ?: return null
    val nth =
        day.nthOfPeriod?.takeIf { it != 0 }
            ?: rule.bySetPosition.singleOrNull()
    return nth?.let { NthDay(day.day, it) }
}

/** Whether [rule] is exactly representable by the simple frequency preset. */
public fun isSimpleRecurrenceRule(rule: RecurrenceRule): Boolean =
    EditorFrequency.entries.any { it.wireValue == rule.frequency } &&
        rule.interval == 1 &&
        rule.byDay.isEmpty() &&
        rule.byMonthDay.isEmpty() &&
        rule.byMonth.isEmpty() &&
        rule.byYearDay.isEmpty() &&
        rule.byWeekNo.isEmpty() &&
        rule.bySetPosition.isEmpty() &&
        rule.count == null &&
        rule.until == null

/** Builds custom-editor state from [rule], or editor defaults when it is null. */
public fun editorValueFromRule(
    rule: RecurrenceRule?,
    eventStart: LocalDateTime,
): RecurrenceEditorValue {
    val startDay = eventStart.dayOfWeek.editorWireValue
    val nthDay = rule?.let(::getNthDay)
    val month = rule?.byMonth?.firstOrNull()?.toIntOrNull()
    return RecurrenceEditorValue(
        frequency = rule.editorFrequency(),
        interval = rule?.interval?.takeIf { it > 0 } ?: 1,
        weekDays = rule.weekDaysOr(startDay),
        monthlyMode = if (nthDay == null) MonthlyMode.DAY else MonthlyMode.NTH,
        monthDay = rule.monthDayOr(eventStart.dayOfMonth),
        nth = nthDay.editorNthOr(eventStart.dayOfMonth),
        nthDay = nthDay?.day?.takeIf { it in editorWeekDays } ?: startDay,
        month = month?.takeIf { it in 1..EDITOR_MONTHS_PER_YEAR } ?: eventStart.monthValue,
        endsMode = rule.editorEndsMode(),
        untilDate = rule.untilDateOr(eventStart),
        count = rule?.count ?: DEFAULT_EDITOR_COUNT,
    )
}

/** Builds the normalized JSCalendar rule represented by [value]. */
public fun buildRuleFromEditorValue(
    value: RecurrenceEditorValue,
    eventStart: LocalDateTime,
): RecurrenceRule {
    val startDay = eventStart.dayOfWeek.editorWireValue
    val termination =
        when (value.endsMode) {
            EndsMode.AFTER -> value.count.coerceAtLeast(1) to null
            EndsMode.ON -> null to value.untilDate.validEditorDate()?.plus("T23:59:59")
            EndsMode.NEVER -> null to null
        }
    val days =
        if (value.frequency == EditorFrequency.WEEKLY) {
            val selected = value.weekDays.ifEmpty { listOf(startDay) }
            editorWeekDays.filter(selected::contains).map(::RecurrenceDay)
        } else if (
            value.frequency in
            setOf(EditorFrequency.MONTHLY, EditorFrequency.YEARLY) &&
            value.monthlyMode == MonthlyMode.NTH
        ) {
            listOf(RecurrenceDay(value.nthDay, value.nth))
        } else {
            emptyList()
        }
    val monthDays =
        if (
            value.frequency in
            setOf(EditorFrequency.MONTHLY, EditorFrequency.YEARLY) &&
            value.monthlyMode == MonthlyMode.DAY
        ) {
            listOf(value.monthDay.coerceIn(1, MAX_MONTH_DAY))
        } else {
            emptyList()
        }
    return RecurrenceRule(
        frequency = value.frequency.wireValue,
        interval = value.interval.coerceAtLeast(1),
        count = termination.first,
        until = termination.second,
        byDay = days,
        byMonth =
            if (value.frequency == EditorFrequency.YEARLY) {
                listOf(value.month.coerceIn(1, EDITOR_MONTHS_PER_YEAR).toString())
            } else {
                emptyList()
            },
        byMonthDay = monthDays,
        firstDayOfWeek = "mo",
        rscale = "gregorian",
        skip = "omit",
    )
}

private fun RecurrenceRule?.weekDaysOr(fallback: String): List<String> {
    if (this?.frequency == "weekly") {
        val days = byDay.map(RecurrenceDay::day).filter(editorWeekDays::contains)
        if (days.isNotEmpty()) return days
    }
    return listOf(fallback)
}

private fun RecurrenceRule?.editorFrequency(): EditorFrequency =
    EditorFrequency.entries.firstOrNull { it.wireValue == this?.frequency }
        ?: EditorFrequency.WEEKLY

private fun RecurrenceRule?.monthDayOr(fallback: Int): Int = this
    ?.byMonthDay
    ?.firstOrNull()
    ?.takeIf { it in 1..MAX_MONTH_DAY }
    ?: fallback

private fun NthDay?.editorNthOr(eventDay: Int): Int = this
    ?.nth
    ?.takeIf { it == -1 || it in 1..MAX_EDITOR_NTH }
    ?: ((eventDay - 1) / EDITOR_DAYS_PER_WEEK + 1).coerceAtMost(MAX_EDITOR_NTH)

private fun RecurrenceRule?.editorEndsMode(): EndsMode = when {
    this?.count != null && count != 0 -> EndsMode.AFTER
    this?.until != null -> EndsMode.ON
    else -> EndsMode.NEVER
}

private fun RecurrenceRule?.untilDateOr(eventStart: LocalDateTime): String =
    this?.until.validEditorDate() ?: eventStart.plusYears(1).toLocalDate().toString()

internal val DayOfWeek.editorWireValue: String
    get() = name.take(2).lowercase()

private const val DEFAULT_EDITOR_COUNT: Int = 12
private const val MAX_EDITOR_NTH: Int = 4
private const val MAX_MONTH_DAY: Int = 31
private const val EDITOR_MONTHS_PER_YEAR: Int = 12
private const val EDITOR_DAYS_PER_WEEK: Int = 7
