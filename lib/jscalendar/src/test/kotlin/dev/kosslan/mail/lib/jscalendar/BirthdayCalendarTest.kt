package dev.kosslan.mail.lib.jscalendar

import java.time.Instant
import java.time.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BirthdayCalendarTest {
    @Test
    fun `generates one all-day event per year for partial birthdays`() {
        val contact =
            BirthdayContact(
                id = "ada",
                displayName = "Ada Lovelace",
                anniversaries =
                    mapOf(
                        "birth" to
                            BirthdayAnniversary(
                                kind = "birth",
                                date = BirthdayDate.Partial(month = 12, day = 10),
                            ),
                    ),
            )

        val events =
            generateBirthdayEvents(
                contacts = listOf(contact),
                rangeStart = LocalDate.parse("2025-01-01"),
                rangeEnd = LocalDate.parse("2026-12-31"),
            )

        assertEquals(
            listOf("2025-12-10T00:00:00", "2026-12-10T00:00:00"),
            events.map { it.start },
        )
        assertTrue(events.all(CalendarEvent::showWithoutTime))
        assertTrue(events.all { it.title == "🎂 Ada Lovelace" })
    }

    @Test
    fun `full birthday includes the age and timestamp shape is accepted`() {
        val contacts =
            listOf(
                birthdayContact(
                    "grace",
                    "Grace Hopper",
                    BirthdayDate.Full(LocalDate.parse("1906-12-09")),
                ),
                birthdayContact(
                    "alan",
                    "Alan Turing",
                    BirthdayDate.Timestamp(Instant.parse("1912-06-23T00:00:00Z")),
                ),
            )

        val events =
            generateBirthdayEvents(
                contacts,
                LocalDate.parse("2026-01-01"),
                LocalDate.parse("2026-12-31"),
            )

        assertEquals(
            listOf("🎂 Alan Turing (114)", "🎂 Grace Hopper (120)"),
            events.sortedBy { it.start }.map { it.title },
        )
    }

    @Test
    fun `February 29 birthday clamps to February 28 outside leap years`() {
        val event =
            generateBirthdayEvents(
                contacts =
                    listOf(
                        birthdayContact(
                            "leap",
                            "Leap Person",
                            BirthdayDate.Partial(month = 2, day = 29, year = 2000),
                        ),
                    ),
                rangeStart = LocalDate.parse("2025-02-01"),
                rangeEnd = LocalDate.parse("2025-03-01"),
            ).single()

        assertEquals("2025-02-28T00:00:00", event.start)
        assertEquals("🎂 Leap Person (25)", event.title)
    }

    @Test
    fun `ignores non-birth anniversaries invalid partial dates and blank names`() {
        val contacts =
            listOf(
                BirthdayContact(
                    id = "wedding",
                    displayName = "Couple",
                    anniversaries =
                        mapOf(
                            "anniversary" to
                                BirthdayAnniversary(
                                    "wedding",
                                    BirthdayDate.Full(LocalDate.parse("2020-01-01")),
                                ),
                        ),
                ),
                birthdayContact("invalid", "Invalid", BirthdayDate.Partial(month = 13, day = 1)),
                birthdayContact("blank", " ", BirthdayDate.Partial(month = 1, day = 1)),
            )

        assertTrue(
            generateBirthdayEvents(
                contacts,
                LocalDate.parse("2026-01-01"),
                LocalDate.parse("2026-12-31"),
            ).isEmpty(),
        )
    }
}

private fun birthdayContact(id: String, name: String, date: BirthdayDate): BirthdayContact =
    BirthdayContact(
        id = id,
        displayName = name,
        anniversaries = mapOf("birth" to BirthdayAnniversary("birth", date)),
    )
