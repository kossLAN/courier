package dev.kosslan.mail.core.model

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.Locale
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DateFormattingTest {
    private val options =
        ListDateOptions(
            dateFormat = DateFormat.SMART,
            timeFormat = TimeFormat.TWENTY_FOUR_HOUR,
            locale = Locale.ENGLISH,
        )

    @Test
    fun `returns empty string for an invalid date`() {
        assertEquals("", formatListDate("not-a-date", options, NOW, ZoneOffset.UTC))
    }

    @Test
    fun `relative minutes hours days ago`() {
        val relative = options.copy(dateFormat = DateFormat.RELATIVE)

        assertEquals(
            "5m ago",
            formatListDate(NOW.minusSeconds(5 * 60L), relative, NOW, ZoneOffset.UTC),
        )
        assertEquals(
            "3h ago",
            formatListDate(NOW.minusSeconds(3 * 3_600L), relative, NOW, ZoneOffset.UTC),
        )
        assertEquals(
            "2d ago",
            formatListDate(NOW.minusSeconds(2 * 86_400L), relative, NOW, ZoneOffset.UTC),
        )
    }

    @Test
    fun `relative Just now under a minute`() {
        assertEquals(
            "Just now",
            formatListDate(
                NOW.minusSeconds(10),
                options.copy(dateFormat = DateFormat.RELATIVE),
                NOW,
                ZoneOffset.UTC,
            ),
        )
    }

    @Test
    fun `smart same-day shows time only 24h no AM PM`() {
        val output = formatListDate(NOW, options, NOW, ZoneOffset.UTC)

        assertFalse(output.contains("AM"))
        assertFalse(output.contains("PM"))
        assertTrue(output.matches(Regex("""^\d{1,2}:\d{2}$""")))
    }

    @Test
    fun `smart older than a week shows a numeric date`() {
        val output =
            formatListDate(
                "2026-01-01T09:00:00Z",
                options,
                NOW,
                ZoneOffset.UTC,
            )

        assertTrue(output.contains("2026"))
    }

    @Test
    fun `full always includes the year`() {
        val output =
            formatListDate(
                "2026-04-28T15:31:00Z",
                options.copy(dateFormat = DateFormat.FULL),
                NOW,
                ZoneOffset.UTC,
            )

        assertTrue(output.contains("2026"))
    }

    @Test
    fun `clock time follows the twelve hour setting`() {
        val time = LocalTime.of(14, 5)

        assertEquals("2:05 PM", formatClockTime(time, TimeFormat.TWELVE_HOUR, Locale.ENGLISH))
        assertEquals("14:05", formatClockTime(time, TimeFormat.TWENTY_FOUR_HOUR, Locale.ENGLISH))
    }

    @Test
    fun `clock time keeps single digit twenty four hour hours bare`() {
        val time = LocalTime.of(9, 30)

        assertEquals("9:30", formatClockTime(time, TimeFormat.TWENTY_FOUR_HOUR, Locale.ENGLISH))
        assertEquals("9:30 AM", formatClockTime(time, TimeFormat.TWELVE_HOUR, Locale.ENGLISH))
    }

    private companion object {
        val NOW: Instant = Instant.parse("2026-05-30T12:00:00Z")
    }
}
