package dev.kosslan.mail.feature.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalendarUiStateTest {
    @Test
    fun `year overview drills back up to the month grid`() {
        assertEquals(CalendarView.MONTH, drillUpTarget(CalendarView.YEAR))
        assertNull(drillUpTarget(CalendarView.MONTH))
    }
}
