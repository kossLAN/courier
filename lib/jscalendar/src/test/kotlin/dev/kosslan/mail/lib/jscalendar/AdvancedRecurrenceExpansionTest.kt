package dev.kosslan.mail.lib.jscalendar

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class AdvancedRecurrenceExpansionTest {
    @Test
    fun `monthly byMonthDay accepts the last day of each month`() {
        val result =
            expandAdvanced(
                rule = RecurrenceRule("monthly", count = 3, byMonthDay = listOf(-1)),
                start = "2026-01-31T09:00:00",
                before = "2026-05-01T00:00:00",
            )

        assertEquals(
            listOf(
                "2026-01-31T09:00:00",
                "2026-02-28T09:00:00",
                "2026-03-31T09:00:00",
            ),
            result.map(CalendarEvent::start),
        )
    }

    @Test
    fun `monthly bySetPosition selects the last weekday`() {
        val weekdays =
            listOf("mo", "tu", "we", "th", "fr").map(::RecurrenceDay)
        val result =
            expandAdvanced(
                rule =
                    RecurrenceRule(
                        frequency = "monthly",
                        count = 3,
                        byDay = weekdays,
                        bySetPosition = listOf(-1),
                    ),
                start = "2026-01-30T09:00:00",
                before = "2026-05-01T00:00:00",
            )

        assertEquals(
            listOf(
                "2026-01-30T09:00:00",
                "2026-02-27T09:00:00",
                "2026-03-31T09:00:00",
            ),
            result.map(CalendarEvent::start),
        )
    }

    @Test
    fun `yearly byMonth and byMonthDay skips invalid leap days`() {
        val result =
            expandAdvanced(
                rule =
                    RecurrenceRule(
                        frequency = "yearly",
                        count = 2,
                        byMonth = listOf("2"),
                        byMonthDay = listOf(29),
                    ),
                start = "2024-02-29T09:00:00",
                before = "2030-01-01T00:00:00",
            )

        assertEquals(
            listOf("2024-02-29T09:00:00", "2028-02-29T09:00:00"),
            result.map(CalendarEvent::start),
        )
    }

    @Test
    fun `yearly negative byYearDay selects the last day`() {
        val result =
            expandAdvanced(
                rule = RecurrenceRule("yearly", count = 3, byYearDay = listOf(-1)),
                start = "2024-12-31T09:00:00",
                before = "2028-01-01T00:00:00",
            )

        assertEquals(
            listOf(
                "2024-12-31T09:00:00",
                "2025-12-31T09:00:00",
                "2026-12-31T09:00:00",
            ),
            result.map(CalendarEvent::start),
        )
    }

    @Test
    fun `yearly byWeekNo and byDay selects the ISO week weekday`() {
        val result =
            expandAdvanced(
                rule =
                    RecurrenceRule(
                        frequency = "yearly",
                        count = 3,
                        byWeekNo = listOf(1),
                        byDay = listOf(RecurrenceDay("mo")),
                    ),
                start = "2024-01-01T09:00:00",
                before = "2027-01-01T00:00:00",
            )

        assertEquals(
            listOf(
                "2024-01-01T09:00:00",
                "2024-12-30T09:00:00",
                "2025-12-29T09:00:00",
            ),
            result.map(CalendarEvent::start),
        )
    }
}

private fun expandAdvanced(
    rule: RecurrenceRule,
    start: String,
    before: String,
): List<CalendarEvent> = expandRecurringEvents(
    events =
        listOf(
            CalendarEvent(
                id = "master",
                uid = "uid-1",
                title = "Recurring",
                start = start,
                calendarIds = mapOf("cal-1" to true),
                recurrenceRules = listOf(rule),
            ),
        ),
    rangeStart = start.substringBefore('T') + "T00:00:00",
    rangeEnd = before,
)
