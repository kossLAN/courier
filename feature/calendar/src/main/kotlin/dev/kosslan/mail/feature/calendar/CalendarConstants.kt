package dev.kosslan.mail.feature.calendar

import java.time.LocalTime

/** Canonical calendar constants shared across the month, year, and editor surfaces. */
internal const val DAYS_PER_WEEK: Int = 7

internal const val MONTHS_PER_YEAR: Int = 12

/** Rows every month grid renders, and the height of the observed event window. */
internal const val MONTH_GRID_WEEKS: Int = 6

internal const val MINUTES_PER_DAY: Long = 24L * 60

/** Default start for events created without an explicit slot. */
internal val DEFAULT_EVENT_START: LocalTime = LocalTime.of(9, 0)

/** Default "after N occurrences" recurrence count offered by the editor. */
internal const val DEFAULT_RECURRENCE_COUNT: String = "12"
