package dev.kosslan.mail.feature.calendar

import dev.kosslan.mail.core.model.CalendarEvent
import dev.kosslan.mail.core.model.formatClockTime
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Calendar-specific date and time labels composed on top of the canonical
 * [formatClockTime] clock-pattern owner in `core/model`.
 */
internal fun eventStartTimeLabel(
    event: CalendarEvent,
    display: CalendarDisplayConfig,
    locale: Locale,
): String = formatClockTime(event.localStart.toLocalTime(), display.timeFormat, locale)

internal fun clockLabel(
    value: ZonedDateTime,
    display: CalendarDisplayConfig,
    locale: Locale,
): String = formatClockTime(value.toLocalTime(), display.timeFormat, locale)

/** Weekday-and-date label used by the event detail sheet, e.g. "Thu, Jul 23". */
internal fun eventDateLabel(value: ZonedDateTime, locale: Locale): String =
    value.format(patternFormatter("EEE, MMM d", locale))

/** Top-bar title for the visible month, e.g. "July 2026". */
internal fun monthTitleLabel(date: LocalDate, locale: Locale): String =
    date.format(patternFormatter("MMMM yyyy", locale))

/** Editor row label with the year, e.g. "Thu, Jul 23, 2026". */
internal fun fullDateLabel(date: LocalDate, locale: Locale): String =
    date.format(patternFormatter("EEE, MMM d, yyyy", locale))

// Building a formatter parses its pattern; these labels run per list row and
// per mini-month, so cache one formatter per pattern-and-locale pair.
private val formatterCache = ConcurrentHashMap<Pair<String, Locale>, DateTimeFormatter>()

private fun patternFormatter(pattern: String, locale: Locale): DateTimeFormatter =
    formatterCache.getOrPut(pattern to locale) { DateTimeFormatter.ofPattern(pattern, locale) }
