package dev.kosslan.mail.core.data.calendar

import dev.kosslan.mail.core.model.CalendarAttendeeDraft
import dev.kosslan.mail.core.model.CalendarEventDraft
import dev.kosslan.mail.core.model.CalendarItemType
import dev.kosslan.mail.core.model.CalendarKey
import dev.kosslan.mail.core.model.CalendarRecurrenceDay
import dev.kosslan.mail.core.model.CalendarRecurrenceFrequency
import dev.kosslan.mail.core.model.CalendarRecurrenceRule
import java.time.LocalDateTime
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

class CalendarWriteMappersTest {
    @Test
    fun `task mapper writes recurrence reminders and task progress`() {
        val payload =
            draft().copy(
                type = CalendarItemType.TASK,
                recurrence =
                    CalendarRecurrenceRule(
                        frequency = CalendarRecurrenceFrequency.WEEKLY,
                        interval = 2,
                        count = 6,
                        weekDays = setOf("fr", "mo"),
                    ),
                reminderMinutesBefore = listOf(30, 0, 30),
                progress = "in-process",
                due = LocalDateTime.parse("2026-07-23T12:00:00"),
                priority = 3,
                percentComplete = 40,
            ).toJson(uid = "task-uid")

        assertEquals("Task", payload["@type"]?.jsonPrimitive?.content)
        val rule = payload.getValue("recurrenceRules").jsonArray.single().jsonObject
        assertEquals("weekly", rule["frequency"]?.jsonPrimitive?.content)
        assertEquals(
            listOf("mo", "fr"),
            rule
                .getValue("byDay")
                .jsonArray
                .map { it.jsonObject.getValue("day").jsonPrimitive.content },
        )
        assertEquals(2, payload.getValue("alerts").jsonObject.size)
        assertEquals("in-process", payload["progress"]?.jsonPrimitive?.content)
        assertEquals(40, payload["percentComplete"]?.jsonPrimitive?.content?.toInt())
    }

    @Test
    fun `location writes one named JSCalendar location entry`() {
        val payload = draft().copy(location = "  Studio 4  ").toJson(uid = "event-uid")

        val location =
            payload
                .getValue("locations")
                .jsonObject
                .getValue("location")
                .jsonObject
        assertEquals("Location", location["@type"]?.jsonPrimitive?.content)
        assertEquals("Studio 4", location["name"]?.jsonPrimitive?.content)
    }

    @Test
    fun `blank location clears the field on update but stays absent on create`() {
        val update = draft().copy(location = " ").toJson()
        val create = draft().copy(location = null).toJson(uid = "event-uid")

        assertSame(JsonNull, update.getValue("locations"))
        assertEquals(false, create.containsKey("locations"))
    }

    @Test
    fun `create omits null-valued properties that updates clear with null`() {
        val create =
            draft().copy(description = null, timeZone = null).toJson(uid = "event-uid")
        val update = draft().copy(description = null, timeZone = null).toJson()

        // RFC 8620 forbids null values inside /set create objects.
        assertEquals(false, create.containsKey("description"))
        assertEquals(false, create.containsKey("timeZone"))
        assertSame(JsonNull, update.getValue("description"))
        assertSame(JsonNull, update.getValue("timeZone"))
    }

    @Test
    fun `recurrence mapper retains advanced JSCalendar selectors`() {
        val payload =
            draft().copy(
                recurrence =
                    CalendarRecurrenceRule(
                        frequency = CalendarRecurrenceFrequency.YEARLY,
                        months = setOf("2"),
                        monthDays = setOf(29),
                        daySelectors = listOf(CalendarRecurrenceDay("th", -1)),
                        setPositions = setOf(-1),
                    ),
            ).toJson(uid = "event-uid")

        val rule = payload.getValue("recurrenceRules").jsonArray.single().jsonObject
        assertEquals(
            listOf("2"),
            rule.getValue("byMonth").jsonArray.map {
                it.jsonPrimitive.content
            },
        )
        assertEquals(listOf("29"), rule.getValue("byMonthDay").jsonArray.map { it.toString() })
        assertEquals(listOf("-1"), rule.getValue("bySetPosition").jsonArray.map { it.toString() })
        assertEquals(
            "-1",
            rule
                .getValue("byDay")
                .jsonArray
                .single()
                .jsonObject
                .getValue("nthOfPeriod")
                .toString(),
        )
    }

    @Test
    fun `updating without recurrence sends an explicit removal`() {
        val payload = draft().toJson(includeRecurrence = true)

        assertEquals(JsonArray(emptyList()), payload["recurrenceRules"])
    }

    @Test
    fun `updating without reminders sends an explicit removal`() {
        val payload = draft().toJson()

        assertSame(JsonNull, payload["alerts"])
    }

    @Test
    fun `meeting mapper writes Stalwart calendarAddress participants and replyTo`() {
        val payload =
            draft().copy(
                attendees =
                    listOf(
                        CalendarAttendeeDraft(
                            id = "guest/one",
                            name = "Guest",
                            email = "guest@example.com",
                        ),
                    ),
            ).toJson(uid = "meeting-uid", organizerEmail = "me@example.com")

        val participants = payload.getValue("participants").jsonObject
        assertEquals(
            "mailto:me@example.com",
            participants
                .getValue("owner")
                .jsonObject
                .getValue("calendarAddress")
                .jsonPrimitive
                .content,
        )
        assertEquals(
            "mailto:guest@example.com",
            participants
                .getValue("guest/one")
                .jsonObject
                .getValue("calendarAddress")
                .jsonPrimitive
                .content,
        )
        assertEquals(
            "mailto:me@example.com",
            payload
                .getValue("replyTo")
                .jsonObject
                .getValue("imip")
                .jsonPrimitive
                .content,
        )
    }

    @Test
    fun `updating with an empty attendee list explicitly removes participants`() {
        val payload = draft().toJson()

        assertSame(JsonNull, payload["participants"])
    }

    @Test
    fun `meeting updates retain participant identifiers and statuses`() {
        val payload =
            draft().copy(
                attendees =
                    listOf(
                        CalendarAttendeeDraft(
                            id = "guest-id",
                            name = "Guest",
                            email = "guest@example.com",
                            participationStatus = "accepted",
                            expectsReply = false,
                        ),
                    ),
                organizerParticipantId = "organizer-id",
            ).toJson(organizerEmail = "me@example.com")

        val participants = payload.getValue("participants").jsonObject
        assertEquals(setOf("organizer-id", "guest-id"), participants.keys)
        val guest = participants.getValue("guest-id").jsonObject
        assertEquals("accepted", guest.getValue("participationStatus").jsonPrimitive.content)
        assertEquals("false", guest.getValue("expectReply").jsonPrimitive.content)
    }
}

private fun draft(): CalendarEventDraft = CalendarEventDraft(
    calendar = CalendarKey(TEST_LOCAL_ACCOUNT_ID, "acc-1", "cal-1"),
    title = "Planning",
    start = LocalDateTime.parse("2026-07-23T10:00:00"),
)
