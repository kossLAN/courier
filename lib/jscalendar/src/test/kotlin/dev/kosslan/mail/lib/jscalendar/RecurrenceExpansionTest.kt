package dev.kosslan.mail.lib.jscalendar

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RecurrenceExpansionTest {
    @Test
    fun `expands a daily rule with count`() {
        val result = expand(listOf(recurring(RecurrenceRule("daily", count = 3))))

        assertEquals(
            listOf(
                "2026-04-06T09:00:00",
                "2026-04-07T09:00:00",
                "2026-04-08T09:00:00",
            ),
            result.map(CalendarEvent::start),
        )
        assertEquals("master:2026-04-07T09:00:00", result[1].id)
        assertEquals("master", result[1].originalId)
    }

    @Test
    fun `respects until and stays within range`() {
        val result =
            expand(
                listOf(
                    recurring(
                        RecurrenceRule(
                            frequency = "daily",
                            until = "2026-04-08T09:00:00",
                        ),
                    ),
                ),
            )

        assertEquals(
            listOf(
                "2026-04-06T09:00:00",
                "2026-04-07T09:00:00",
                "2026-04-08T09:00:00",
            ),
            result.map(CalendarEvent::start),
        )
    }

    @Test
    fun `expands a weekly rule on specific byDay values`() {
        val result =
            expand(
                listOf(
                    recurring(
                        RecurrenceRule(
                            frequency = "weekly",
                            byDay = listOf(RecurrenceDay("mo"), RecurrenceDay("we")),
                            count = 4,
                        ),
                    ),
                ),
            )

        assertEquals(
            listOf(
                "2026-04-06T09:00:00",
                "2026-04-08T09:00:00",
                "2026-04-13T09:00:00",
                "2026-04-15T09:00:00",
            ),
            result.map(CalendarEvent::start),
        )
    }

    @Test
    fun `expands an every-5-weeks rule`() {
        val result =
            expand(
                listOf(recurring(RecurrenceRule("weekly", interval = 5))),
                before = "2026-08-01T00:00:00",
            )

        assertEquals(
            listOf(
                "2026-04-06T09:00:00",
                "2026-05-11T09:00:00",
                "2026-06-15T09:00:00",
                "2026-07-20T09:00:00",
            ),
            result.map(CalendarEvent::start),
        )
    }

    @Test
    fun `expands an every-5-weeks series started long before the visible range`() {
        val result =
            expand(
                listOf(
                    recurring(
                        RecurrenceRule("weekly", interval = 5),
                        start = "2025-01-06T09:00:00",
                    ),
                ),
                after = "2026-05-01T00:00:00",
                before = "2026-08-01T00:00:00",
            )

        assertEquals(
            listOf(
                "2026-05-11T09:00:00",
                "2026-06-15T09:00:00",
                "2026-07-20T09:00:00",
            ),
            result.map(CalendarEvent::start),
        )
    }

    @Test
    fun `expands an every-2-months rule`() {
        val result =
            expand(
                listOf(recurring(RecurrenceRule("monthly", interval = 2))),
                before = "2026-12-31T00:00:00",
            )

        assertEquals(
            listOf(
                "2026-04-06T09:00:00",
                "2026-06-06T09:00:00",
                "2026-08-06T09:00:00",
                "2026-10-06T09:00:00",
                "2026-12-06T09:00:00",
            ),
            result.map(CalendarEvent::start),
        )
    }

    @Test
    fun `expands monthly on the 6th`() {
        val result =
            expand(
                listOf(recurring(RecurrenceRule("monthly", count = 3))),
                before = "2026-12-31T00:00:00",
            )

        assertEquals(
            listOf(
                "2026-04-06T09:00:00",
                "2026-05-06T09:00:00",
                "2026-06-06T09:00:00",
            ),
            result.map(CalendarEvent::start),
        )
    }

    @Test
    fun `expands monthly second Wednesday using byDay nthOfPeriod`() {
        val result =
            expand(
                listOf(
                    recurring(
                        RecurrenceRule(
                            frequency = "monthly",
                            byDay = listOf(RecurrenceDay("we", nthOfPeriod = 2)),
                            count = 2,
                        ),
                        start = "2026-04-08T09:00:00",
                    ),
                ),
                before = "2026-12-31T00:00:00",
            )

        assertEquals(
            listOf("2026-04-08T09:00:00", "2026-05-13T09:00:00"),
            result.map(CalendarEvent::start),
        )
    }

    @Test
    fun `skips occurrences marked excluded`() {
        val event =
            recurring(
                rule = RecurrenceRule("daily", count = 3),
                recurrenceOverrides =
                    mapOf(
                        "2026-04-07T09:00:00" to RecurrenceOverride(excluded = true),
                    ),
            )

        assertEquals(
            listOf("2026-04-06T09:00:00", "2026-04-08T09:00:00"),
            expand(listOf(event)).map(CalendarEvent::start),
        )
    }

    @Test
    fun `applies field overrides to a specific occurrence`() {
        val event =
            recurring(
                rule = RecurrenceRule("daily", count = 2),
                recurrenceOverrides =
                    mapOf(
                        "2026-04-07T09:00:00" to RecurrenceOverride(title = "Special"),
                    ),
            )
        val result = expand(listOf(event))

        assertEquals("Recurring", result[0].title)
        assertEquals("Special", result[1].title)
    }

    @Test
    fun `applies a moved occurrence start without losing its recurrence id`() {
        val event =
            recurring(
                rule = RecurrenceRule("daily", count = 2),
                recurrenceOverrides =
                    mapOf(
                        "2026-04-07T09:00:00" to
                            RecurrenceOverride(start = "2026-04-07T11:30:00"),
                    ),
            )

        val moved = expand(listOf(event))[1]

        assertEquals("2026-04-07T11:30:00", moved.start)
        assertEquals("2026-04-07T09:00:00", moved.recurrenceId)
    }

    @Test
    fun `skips a server returned override instance when its master is present`() {
        val master = recurring(RecurrenceRule("daily", count = 2))
        val serverOverride =
            master.copy(
                id = "server-override",
                recurrenceRules = emptyList(),
                recurrenceId = "2026-04-07T09:00:00",
            )

        val result = expand(listOf(master, serverOverride))

        assertEquals(2, result.size)
        assertFalse(result.any { it.id == "server-override" })
    }

    @Test
    fun `returns non-recurring events unchanged`() {
        val single = master().copy(id = "one")
        val result = expand(listOf(single))

        assertEquals(1, result.size)
        assertEquals("one", result[0].id)
    }

    @Test
    fun `returns occurrences only within the requested window`() {
        val result =
            expand(
                listOf(recurring(RecurrenceRule("daily", count = 30))),
                after = "2026-04-10T00:00:00",
                before = "2026-04-13T00:00:00",
            )

        assertEquals(
            listOf(
                "2026-04-10T09:00:00",
                "2026-04-11T09:00:00",
                "2026-04-12T09:00:00",
            ),
            result.map(CalendarEvent::start),
        )
    }

    @Test
    fun `removes occurrences generated by excluded rules`() {
        val event =
            recurring(
                rule = RecurrenceRule("daily"),
                start = "2025-01-06T09:00:00",
                excludedRules =
                    listOf(
                        RecurrenceRule(
                            frequency = "weekly",
                            byDay = listOf(RecurrenceDay("tu")),
                        ),
                    ),
            )
        val result =
            expand(
                listOf(event),
                after = "2025-01-06T00:00:00",
                before = "2025-01-13T00:00:00",
            )
        val days = result.map { it.start.substring(0, 10) }

        assertFalse("2025-01-07" in days)
        assertTrue("2025-01-06" in days)
        assertTrue("2025-01-08" in days)
        assertEquals(6, result.size)
    }

    @Test
    fun `expands a daily series started years before the visible range`() {
        val result =
            expand(
                listOf(
                    recurring(
                        RecurrenceRule("daily"),
                        start = "2022-01-03T09:00:00",
                    ),
                ),
                after = "2025-06-02T00:00:00",
                before = "2025-06-05T00:00:00",
            )

        assertEquals(
            listOf(
                "2025-06-02T09:00:00",
                "2025-06-03T09:00:00",
                "2025-06-04T09:00:00",
            ),
            result.map(CalendarEvent::start),
        )
    }

    @Test
    fun `expands a weekly series started years before the visible range`() {
        val result =
            expand(
                listOf(
                    recurring(
                        RecurrenceRule("weekly"),
                        start = "2020-01-06T09:00:00",
                    ),
                ),
                after = "2025-06-01T00:00:00",
                before = "2025-06-30T00:00:00",
            )

        assertEquals(
            listOf("2025-06-02", "2025-06-09", "2025-06-16", "2025-06-23"),
            result.map { it.start.substring(0, 10) },
        )
    }

    @Test
    fun `still respects count for old series (no fast-forward shortcut)`() {
        val result =
            expand(
                listOf(
                    recurring(
                        RecurrenceRule("daily", count = 5),
                        start = "2025-01-06T09:00:00",
                    ),
                ),
                after = "2025-06-01T00:00:00",
                before = "2025-06-30T00:00:00",
            )

        assertTrue(result.isEmpty())
    }

    @Test
    fun `keeps wall time across a DST transition in the event timezone`() {
        val event =
            recurring(
                rule = RecurrenceRule("weekly"),
                start = "2025-03-03T10:00:00",
            ).copy(
                timeZone = "America/New_York",
                utcStart = "2025-03-03T15:00:00Z",
                utcEnd = "2025-03-03T16:00:00Z",
            )
        val result =
            expand(
                listOf(event),
                after = "2025-03-03T00:00:00",
                before = "2025-03-17T00:00:00",
            )

        assertEquals("2025-03-03T15:00:00.000Z", result[0].utcStart)
        assertEquals("2025-03-10T14:00:00.000Z", result[1].utcStart)
        assertEquals("2025-03-10T15:00:00.000Z", result[1].utcEnd)
    }
}

private fun expand(
    events: List<CalendarEvent>,
    after: String = "2026-04-01T00:00:00",
    before: String = "2026-04-30T00:00:00",
): List<CalendarEvent> = expandRecurringEvents(events, after, before)

private fun recurring(
    rule: RecurrenceRule,
    start: String = "2026-04-06T09:00:00",
    recurrenceOverrides: Map<String, RecurrenceOverride> = emptyMap(),
    excludedRules: List<RecurrenceRule> = emptyList(),
): CalendarEvent = master().copy(
    start = start,
    recurrenceRules = listOf(rule),
    excludedRecurrenceRules = excludedRules,
    recurrenceOverrides = recurrenceOverrides,
)

private fun master(): CalendarEvent = CalendarEvent(
    id = "master",
    uid = "uid-1",
    title = "Recurring",
    start = "2026-04-06T09:00:00",
    duration = "PT1H",
    calendarIds = mapOf("cal-1" to true),
)
