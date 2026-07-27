package dev.kosslan.mail.lib.jscalendar

import kotlin.math.roundToInt

/** Parses a JSCalendar offset into minutes before the anchor, or null when malformed. */
public fun offsetToMinutesBefore(offset: String?): Int? {
    val match = offset?.let(DURATION_OFFSET_REGEX::matchEntire) ?: return null
    val weeks = match.groupValues[WEEKS_GROUP].toIntOrNull() ?: 0
    val days = match.groupValues[DAYS_GROUP].toIntOrNull() ?: 0
    val hours = match.groupValues[HOURS_GROUP].toIntOrNull() ?: 0
    val minutes = match.groupValues[MINUTES_GROUP].toIntOrNull() ?: 0
    val seconds = match.groupValues[SECONDS_GROUP].toIntOrNull() ?: 0
    val total = weeks * MINUTES_PER_WEEK +
        days * MINUTES_PER_DAY +
        hours * MINUTES_PER_HOUR +
        minutes +
        (seconds / SECONDS_PER_MINUTE.toDouble()).roundToInt()
    return if (match.groupValues[1] == "-") total else -total
}

/** Encodes [minutesBefore] as a JSCalendar offset duration. */
public fun minutesBeforeToOffset(minutesBefore: Int): String {
    if (minutesBefore == 0) return "PT0S"
    var remaining = kotlin.math.abs(minutesBefore)
    val days = remaining / MINUTES_PER_DAY
    remaining -= days * MINUTES_PER_DAY
    val hours = remaining / MINUTES_PER_HOUR
    remaining -= hours * MINUTES_PER_HOUR
    val value =
        buildString {
            append('P')
            if (days > 0) append(days).append('D')
            if (hours > 0 || remaining > 0) {
                append('T')
                if (hours > 0) append(hours).append('H')
                if (remaining > 0) append(remaining).append('M')
            }
        }
    return (if (minutesBefore > 0) "-" else "") + value
}

/** Extracts supported offset alerts, de-duplicated in largest-lead-time-first order. */
public fun alertsToReminders(alerts: Map<String, CalendarAlert>?): List<Reminder> = alerts
    ?.values
    ?.mapNotNull { alert ->
        offsetToMinutesBefore(alert.trigger.offset)?.let(::Reminder)
    }?.distinct()
    ?.sortedByDescending(Reminder::minutesBefore)
    .orEmpty()

/** Converts reminders to stable display-alert entries, or null when no reminders exist. */
public fun remindersToAlerts(reminders: List<Reminder>): Map<String, CalendarAlert>? = reminders
    .takeIf(List<Reminder>::isNotEmpty)
    ?.mapIndexed { index, reminder ->
        "reminder-${index + 1}" to
            CalendarAlert(
                trigger = CalendarTrigger(minutesBeforeToOffset(reminder.minutesBefore)),
                action = "display",
            )
    }?.toMap()

/** Formats one alert lead time using the RN editor's English oracle text. */
public fun formatReminder(minutesBefore: Int): String = when {
    minutesBefore == 0 -> "At time of event"

    minutesBefore < 0 -> "${kotlin.math.abs(minutesBefore)} minutes after"

    minutesBefore < MINUTES_PER_HOUR ->
        "$minutesBefore minute${pluralSuffix(minutesBefore)} before"

    minutesBefore < MINUTES_PER_DAY && minutesBefore % MINUTES_PER_HOUR == 0 -> {
        val hours = minutesBefore / MINUTES_PER_HOUR
        "$hours hour${pluralSuffix(hours)} before"
    }

    minutesBefore < MINUTES_PER_DAY -> "$minutesBefore minutes before"

    minutesBefore < MINUTES_PER_WEEK && minutesBefore % MINUTES_PER_DAY == 0 -> {
        val days = minutesBefore / MINUTES_PER_DAY
        "$days day${pluralSuffix(days)} before"
    }

    minutesBefore < MINUTES_PER_WEEK ->
        "${minutesBefore / MINUTES_PER_HOUR} hours before"

    minutesBefore % MINUTES_PER_WEEK == 0 -> {
        val weeks = minutesBefore / MINUTES_PER_WEEK
        "$weeks week${pluralSuffix(weeks)} before"
    }

    else -> "${minutesBefore / MINUTES_PER_DAY} days before"
}

private fun pluralSuffix(value: Int): String = if (value == 1) "" else "s"

private val DURATION_OFFSET_REGEX =
    Regex("""^(-?)P(?:(\d+)W)?(?:(\d+)D)?(?:T(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?)?$""")
private const val SECONDS_PER_MINUTE = 60
private const val MINUTES_PER_HOUR = 60
private const val MINUTES_PER_DAY = 24 * MINUTES_PER_HOUR
private const val MINUTES_PER_WEEK = 7 * MINUTES_PER_DAY
private const val WEEKS_GROUP = 2
private const val DAYS_GROUP = 3
private const val HOURS_GROUP = 4
private const val MINUTES_GROUP = 5
private const val SECONDS_GROUP = 6
