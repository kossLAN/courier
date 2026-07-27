package dev.kosslan.mail.core.model

import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.serialization.Serializable

/** Date styles supported by the mail-list formatter. */
@Serializable
public enum class DateFormat {
    /** Time today, weekday and time this week, otherwise a locale date. */
    SMART,

    /** Compact elapsed time for the last week, otherwise a locale date. */
    RELATIVE,

    /** Locale date and time for every message. */
    FULL,
}

/** Clock styles supported by the mail-list formatter. */
@Serializable
public enum class TimeFormat {
    /** Twelve-hour time with an AM or PM marker. */
    TWELVE_HOUR,

    /** Twenty-four-hour time without an AM or PM marker. */
    TWENTY_FOUR_HOUR,
}

/**
 * User-controlled inputs for [formatListDate].
 *
 * @property dateFormat age-bucketing style
 * @property timeFormat twelve- or twenty-four-hour clock
 * @property locale locale used for weekday and date names
 */
public data class ListDateOptions(
    public val dateFormat: DateFormat,
    public val timeFormat: TimeFormat,
    public val locale: Locale,
)

/** Formats an ISO-8601 timestamp for an email list, or returns an empty string when invalid. */
public fun formatListDate(
    value: String,
    options: ListDateOptions,
    now: Instant = Instant.now(),
    zoneId: ZoneId = ZoneId.systemDefault(),
): String {
    val instant = runCatching { Instant.parse(value) }.getOrNull() ?: return ""
    return formatListDate(instant, options, now, zoneId)
}

/** Formats [value] using the same age buckets as the RN behavioral reference. */
public fun formatListDate(
    value: Instant,
    options: ListDateOptions,
    now: Instant = Instant.now(),
    zoneId: ZoneId = ZoneId.systemDefault(),
): String {
    val date = value.atZone(zoneId)
    val current = now.atZone(zoneId)
    return when (options.dateFormat) {
        DateFormat.RELATIVE -> formatRelative(value, now, date, current, options.locale)
        DateFormat.FULL -> "${formatDate(date, options.locale)} ${formatTime(date, options)}"
        DateFormat.SMART -> formatSmart(date, current, options)
    }
}

private fun formatRelative(
    value: Instant,
    now: Instant,
    date: java.time.ZonedDateTime,
    current: java.time.ZonedDateTime,
    locale: Locale,
): String {
    val elapsed = Duration.between(value, now)
    val minutes = elapsed.toMinutes()
    val hours = elapsed.toHours()
    val days = elapsed.toDays()
    return when {
        minutes < 1 -> "Just now"
        minutes < MINUTES_PER_HOUR -> "${minutes}m ago"
        hours < HOURS_PER_DAY -> "${hours}h ago"
        days < DAYS_PER_WEEK -> "${days}d ago"
        date.year != current.year -> formatDate(date, locale)
        else -> date.format(DateTimeFormatter.ofPattern("MMM d", locale))
    }
}

private fun formatSmart(
    date: java.time.ZonedDateTime,
    current: java.time.ZonedDateTime,
    options: ListDateOptions,
): String {
    val time = formatTime(date, options)
    val daysAgo = Duration.between(date.toInstant(), current.toInstant()).toDays()
    return when {
        date.toLocalDate() == current.toLocalDate() -> time

        daysAgo < DAYS_PER_WEEK -> {
            val weekday =
                date.dayOfWeek
                    .getDisplayName(TextStyle.SHORT, options.locale)
                    .removeSuffix(".")
            "$weekday $time"
        }

        else -> formatDate(date, options.locale)
    }
}

private fun formatDate(date: java.time.ZonedDateTime, locale: Locale): String =
    date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))

private fun formatTime(date: java.time.ZonedDateTime, options: ListDateOptions): String =
    formatClockTime(date.toLocalTime(), options.timeFormat, options.locale)

/** Formats a wall-clock [time] with the user's [timeFormat]; every UI clock label routes here. */
public fun formatClockTime(time: LocalTime, timeFormat: TimeFormat, locale: Locale): String {
    val pattern =
        when (timeFormat) {
            TimeFormat.TWELVE_HOUR -> "h:mm a"
            TimeFormat.TWENTY_FOUR_HOUR -> "H:mm"
        }
    return time.format(DateTimeFormatter.ofPattern(pattern, locale))
}

private const val MINUTES_PER_HOUR: Long = 60
private const val HOURS_PER_DAY: Long = 24
private const val DAYS_PER_WEEK: Long = 7
