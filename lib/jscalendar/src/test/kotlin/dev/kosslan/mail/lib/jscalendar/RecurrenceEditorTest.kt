package dev.kosslan.mail.lib.jscalendar

import java.time.LocalDateTime
import java.util.Locale
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RecurrenceEditorTest {
    @Test
    fun `getNthDay accepts nthOfPeriod and bySetPosition encodings`() {
        assertEquals(
            NthDay("th", 3),
            getNthDay(
                RecurrenceRule(
                    frequency = "monthly",
                    byDay = listOf(RecurrenceDay("th", 3)),
                ),
            ),
        )
        assertEquals(
            NthDay("fr", -1),
            getNthDay(
                RecurrenceRule(
                    frequency = "monthly",
                    byDay = listOf(RecurrenceDay("fr")),
                    bySetPosition = listOf(-1),
                ),
            ),
        )
    }

    @Test
    fun `isSimpleRecurrenceRule only accepts a plain preset`() {
        assertTrue(isSimpleRecurrenceRule(RecurrenceRule("weekly")))
        assertFalse(isSimpleRecurrenceRule(RecurrenceRule("weekly", interval = 2)))
        assertFalse(isSimpleRecurrenceRule(RecurrenceRule("weekly", count = 12)))
        assertFalse(isSimpleRecurrenceRule(RecurrenceRule("hourly")))
    }

    @Test
    fun `buildRecurrenceSummary describes custom monthly rules`() {
        val summary =
            buildRecurrenceSummary(
                RecurrenceRule(
                    frequency = "monthly",
                    interval = 2,
                    count = 12,
                    byDay = listOf(RecurrenceDay("th", 3)),
                ),
                Locale.US,
            )

        assertEquals("Every 2 months on the third Thursday · 12 occurrences", summary)
    }

    @Test
    fun `editorValueFromRule captures custom recurrence state`() {
        val value =
            editorValueFromRule(
                rule =
                    RecurrenceRule(
                        frequency = "yearly",
                        interval = 2,
                        until = "2029-04-30T23:59:59",
                        byMonth = listOf("4"),
                        byDay = listOf(RecurrenceDay("th", -1)),
                    ),
                eventStart = LocalDateTime.parse("2026-04-30T09:00:00"),
            )

        assertEquals(EditorFrequency.YEARLY, value.frequency)
        assertEquals(MonthlyMode.NTH, value.monthlyMode)
        assertEquals(-1, value.nth)
        assertEquals("th", value.nthDay)
        assertEquals(EndsMode.ON, value.endsMode)
        assertEquals("2029-04-30", value.untilDate)
    }

    @Test
    fun `buildRuleFromEditorValue builds sorted weekly days and count`() {
        val rule =
            buildRuleFromEditorValue(
                value =
                    RecurrenceEditorValue(
                        frequency = EditorFrequency.WEEKLY,
                        interval = 0,
                        weekDays = listOf("fr", "mo", "invalid"),
                        endsMode = EndsMode.AFTER,
                        count = 0,
                    ),
                eventStart = LocalDateTime.parse("2026-04-06T09:00:00"),
            )

        assertEquals(1, rule.interval)
        assertEquals(1, rule.count)
        assertEquals(listOf("mo", "fr"), rule.byDay.map(RecurrenceDay::day))
    }
}
