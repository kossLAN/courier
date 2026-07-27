package dev.kosslan.mail.lib.jscalendar

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

/** Stable id of the read-only virtual birthday calendar. */
public const val BIRTHDAY_CALENDAR_ID: String = "__birthday-calendar__"

/** Default yellow used for generated birthday events. */
public const val BIRTHDAY_CALENDAR_COLOR: String = "#eab308"

/** Contact fields needed by the pure birthday event generator. */
public data class BirthdayContact(
    public val id: String,
    public val displayName: String,
    public val anniversaries: Map<String, BirthdayAnniversary>,
)

/** One named contact anniversary. */
public data class BirthdayAnniversary(public val kind: String, public val date: BirthdayDate)

/** Date shapes accepted by JSContact anniversary properties. */
public sealed interface BirthdayDate {
    /** Complete calendar date. */
    public data class Full(public val value: LocalDate) : BirthdayDate

    /** Month and day with an optional birth year. */
    public data class Partial(
        public val month: Int,
        public val day: Int,
        public val year: Int? = null,
    ) : BirthdayDate

    /** Absolute timestamp, interpreted by its UTC calendar date. */
    public data class Timestamp(public val value: Instant) : BirthdayDate
}

/**
 * Generates virtual all-day birthday events in the inclusive requested range.
 *
 * February 29 is clamped to February 28 in non-leap years, matching the
 * behavioral reference.
 */
public fun generateBirthdayEvents(
    contacts: List<BirthdayContact>,
    rangeStart: LocalDate,
    rangeEnd: LocalDate,
): List<CalendarEvent> {
    if (rangeEnd < rangeStart) return emptyList()
    return buildList {
        contacts.forEach { contact ->
            if (contact.displayName.isBlank()) return@forEach
            contact.anniversaries.forEach anniversaryLoop@{ (key, anniversary) ->
                if (anniversary.kind != BIRTHDAY_KIND) return@anniversaryLoop
                val birthday = anniversary.date.parts() ?: return@anniversaryLoop
                for (year in rangeStart.year..rangeEnd.year) {
                    birthday
                        .occurrenceIn(year)
                        ?.takeIf { it >= rangeStart && it <= rangeEnd }
                        ?.let { occurrence -> add(contact.event(key, birthday, occurrence)) }
                }
            }
        }
    }
}

private data class BirthdayParts(val month: Int, val day: Int, val year: Int?)

private fun BirthdayDate.parts(): BirthdayParts? = when (this) {
    is BirthdayDate.Full -> BirthdayParts(value.monthValue, value.dayOfMonth, value.year)

    is BirthdayDate.Partial ->
        BirthdayParts(month, day, year).takeIf {
            month in VALID_MONTHS && day in VALID_DAYS
        }

    is BirthdayDate.Timestamp -> {
        val date = value.atZone(ZoneOffset.UTC).toLocalDate()
        BirthdayParts(date.monthValue, date.dayOfMonth, date.year)
    }
}

private fun BirthdayParts.occurrenceIn(year: Int): LocalDate? {
    if (month !in VALID_MONTHS || day !in VALID_DAYS) return null
    val monthLength = YearMonth.of(year, month).lengthOfMonth()
    return LocalDate.of(year, month, day.coerceAtMost(monthLength))
}

private fun BirthdayContact.event(
    anniversaryKey: String,
    birthday: BirthdayParts,
    occurrence: LocalDate,
): CalendarEvent {
    val age = birthday.year?.let { occurrence.year - it }?.takeIf { it > 0 }
    val ageText = age?.let { " ($it)" }.orEmpty()
    return CalendarEvent(
        id = "birthday-$id-$anniversaryKey-${occurrence.year}",
        uid = "birthday-$id-$anniversaryKey",
        title = "🎂 $displayName$ageText",
        start = "${occurrence}T00:00:00",
        calendarIds = mapOf(BIRTHDAY_CALENDAR_ID to true),
        duration = "P1D",
        showWithoutTime = true,
    )
}

private const val BIRTHDAY_KIND = "birth"
private val VALID_MONTHS = 1..12
private val VALID_DAYS = 1..31
