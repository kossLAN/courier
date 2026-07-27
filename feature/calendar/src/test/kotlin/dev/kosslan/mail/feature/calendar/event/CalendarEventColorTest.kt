package dev.kosslan.mail.feature.calendar.event

import androidx.compose.ui.graphics.Color
import dev.kosslan.mail.core.model.Calendar
import dev.kosslan.mail.core.model.CalendarKey
import org.junit.Assert.assertEquals
import org.junit.Test

class CalendarEventColorTest {
    @Test
    fun `valid hex colors parse with an opaque alpha`() {
        assertEquals(
            Color(0xFF3B82F6),
            calendar(color = "#3b82f6").displayColor(FALLBACK),
        )
    }

    @Test
    fun `invalid hex values fall back to the theme color`() {
        assertEquals(FALLBACK, calendar(color = "#3b82").displayColor(FALLBACK))
        assertEquals(FALLBACK, calendar(color = "#3b82f6ff").displayColor(FALLBACK))
        assertEquals(FALLBACK, calendar(color = "#3b82zz").displayColor(FALLBACK))
        assertEquals(FALLBACK, calendar(color = null).displayColor(FALLBACK))
        assertEquals(FALLBACK, (null as Calendar?).displayColor(FALLBACK))
    }

    @Test
    fun `event chips keep readable content on light and dark fills`() {
        assertEquals(Color.Black, onEventColor(Color(0xFFFFF59D)))
        assertEquals(Color.White, onEventColor(Color(0xFF1A237E)))
    }
}

private fun calendar(color: String?): Calendar = Calendar(
    key = CalendarKey("local-account", "acc-1", "cal-1"),
    name = "Personal",
    color = color,
)

private val FALLBACK = Color(0xFF112233)
