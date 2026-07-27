package dev.kosslan.mail.lib.jscalendar

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.ceil

/** Normalizes an all-day duration to at least one whole day. */
public fun normalizeAllDayDuration(duration: String?): String? {
    duration ?: return null
    val days = ceil(parseDuration(duration).toDouble() / MILLIS_PER_DAY).toInt().coerceAtLeast(1)
    return "P${days}D"
}

/** Builds an inclusive whole-day duration. */
public fun buildAllDayDuration(start: LocalDate, inclusiveEnd: LocalDate): String {
    val days = ChronoUnit.DAYS.between(start, inclusiveEnd).toInt().plus(1).coerceAtLeast(1)
    return "P${days}D"
}

private const val MILLIS_PER_DAY = 24 * 60 * 60 * 1_000L
