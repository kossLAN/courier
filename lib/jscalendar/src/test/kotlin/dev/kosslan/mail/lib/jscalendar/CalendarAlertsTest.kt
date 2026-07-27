package dev.kosslan.mail.lib.jscalendar

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CalendarAlertsTest {
    @Test
    fun `parses minute offsets`() {
        assertEquals(15, offsetToMinutesBefore("-PT15M"))
        assertEquals(30, offsetToMinutesBefore("-PT30M"))
    }

    @Test
    fun `parses hour and day offsets`() {
        assertEquals(60, offsetToMinutesBefore("-PT1H"))
        assertEquals(60 * 24, offsetToMinutesBefore("-P1D"))
    }

    @Test
    fun `treats PT0S as at-time (0)`() {
        assertEquals(0, offsetToMinutesBefore("PT0S"))
    }

    @Test
    fun `returns negative minutesBefore for post-start offsets`() {
        assertEquals(-10, offsetToMinutesBefore("PT10M"))
    }

    @Test
    fun `returns null for garbage`() {
        assertNull(offsetToMinutesBefore("nonsense"))
    }

    @Test
    fun `round-trips through offsetToMinutesBefore`() {
        listOf(0, 5, 15, 30, 60, 120, 60 * 24, 60 * 24 * 7).forEach { minutes ->
            assertEquals(minutes, offsetToMinutesBefore(minutesBeforeToOffset(minutes)))
        }
    }

    @Test
    fun `emits PT0S at time of event`() {
        assertEquals("PT0S", minutesBeforeToOffset(0))
    }

    @Test
    fun `extracts and de-dupes reminders, sorted by lead time desc`() {
        val reminders =
            alertsToReminders(
                mapOf(
                    "a" to offsetAlert("-PT15M"),
                    "b" to offsetAlert("-P1D"),
                    "c" to offsetAlert("-PT15M"),
                ),
            )

        assertEquals(listOf(Reminder(60 * 24), Reminder(15)), reminders)
    }

    @Test
    fun `builds an alerts map from reminders`() {
        val alerts = requireNotNull(remindersToAlerts(listOf(Reminder(15), Reminder(0))))

        assertEquals(2, alerts.size)
        assertTrue(alerts.values.map { it.trigger.offset }.contains("-PT15M"))
        assertTrue(alerts.values.map { it.trigger.offset }.contains("PT0S"))
    }

    @Test
    fun `returns undefined for an empty reminder list`() {
        assertNull(remindersToAlerts(emptyList()))
    }

    @Test
    fun `round-trips alerts → reminders → alerts`() {
        val reminders = listOf(Reminder(60), Reminder(10))

        assertEquals(reminders, alertsToReminders(remindersToAlerts(reminders)))
    }

    @Test
    fun `formats common offsets`() {
        assertEquals("At time of event", formatReminder(0))
        assertEquals("15 minutes before", formatReminder(15))
        assertEquals("1 hour before", formatReminder(60))
        assertEquals("1 day before", formatReminder(60 * 24))
        assertEquals("1 week before", formatReminder(60 * 24 * 7))
    }
}

private fun offsetAlert(offset: String): CalendarAlert = CalendarAlert(
    trigger = CalendarTrigger(offset = offset),
    action = "display",
)
