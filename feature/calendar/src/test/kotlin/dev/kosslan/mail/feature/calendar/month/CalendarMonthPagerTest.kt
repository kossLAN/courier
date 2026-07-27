package dev.kosslan.mail.feature.calendar.month

import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Test

class CalendarMonthPagerTest {
    @Test
    fun `page and month conversions round trip across the whole range`() {
        assertEquals(YearMonth.of(2000, 1), monthForPage(pageForMonth(YearMonth.of(2000, 1))))
        assertEquals(YearMonth.of(2026, 7), monthForPage(pageForMonth(YearMonth.of(2026, 7))))
        assertEquals(YearMonth.of(2099, 12), monthForPage(pageForMonth(YearMonth.of(2099, 12))))
    }

    @Test
    fun `range boundaries map to the first and last pages`() {
        assertEquals(0, pageForMonth(YearMonth.of(2000, 1)))
        assertEquals(MONTH_PAGE_COUNT - 1, pageForMonth(YearMonth.of(2099, 12)))
        assertEquals(YearMonth.of(2000, 1), monthForPage(0))
        assertEquals(YearMonth.of(2099, 12), monthForPage(MONTH_PAGE_COUNT - 1))
    }

    @Test
    fun `out-of-range months clamp instead of overflowing`() {
        assertEquals(0, pageForMonth(YearMonth.of(1970, 6)))
        assertEquals(MONTH_PAGE_COUNT - 1, pageForMonth(YearMonth.of(2130, 3)))
        // LocalDate.MIN-style extremes must not wrap around Int math.
        assertEquals(0, pageForMonth(YearMonth.of(-999_999_999, 1)))
        assertEquals(MONTH_PAGE_COUNT - 1, pageForMonth(YearMonth.of(999_999_999, 12)))
    }

    @Test
    fun `year overview indexes clamp into the shared range`() {
        assertEquals(0, yearIndexFor(2000))
        assertEquals(26, yearIndexFor(2026))
        assertEquals(CALENDAR_RANGE_YEARS - 1, yearIndexFor(2099))
        assertEquals(0, yearIndexFor(1970))
        assertEquals(CALENDAR_RANGE_YEARS - 1, yearIndexFor(2130))
    }
}
