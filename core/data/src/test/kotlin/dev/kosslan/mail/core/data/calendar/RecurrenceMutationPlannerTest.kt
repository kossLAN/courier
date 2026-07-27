package dev.kosslan.mail.core.data.calendar

import dev.kosslan.mail.core.database.StoredCalendarEvent
import dev.kosslan.mail.core.model.RecurrenceEditScope
import java.time.LocalDateTime
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

class RecurrenceMutationPlannerTest {
    @Test
    fun `this scope patches an override on the mutable master id`() {
        val plan =
            planner.planEdit(
                master = master(),
                occurrenceStart = date("2026-07-15T09:00:00"),
                changes = json("""{"title":"Only this standup"}"""),
                scope = RecurrenceEditScope.THIS,
                successorUid = "unused",
            ) as CalendarMutationPlan.Update

        assertEquals("series-1", plan.eventId)
        val overrides = plan.changes.getValue("recurrenceOverrides").jsonObject
        assertEquals("Earlier override", overrides.titleAt("2026-07-08T09:00:00"))
        assertEquals("Only this standup", overrides.titleAt("2026-07-15T09:00:00"))
    }

    @Test
    fun `this and future truncates the master and preserves remaining count`() {
        val plan =
            planner.planEdit(
                master = master(),
                occurrenceStart = date("2026-07-15T09:00:00"),
                changes = json("""{"title":"Future standup"}"""),
                scope = RecurrenceEditScope.THIS_AND_FUTURE,
                successorUid = "new-uid",
            ) as CalendarMutationPlan.Split

        assertEquals("series-1", plan.eventId)
        val oldRule =
            plan.oldSeriesChanges
                .getValue("recurrenceRules")
                .jsonArray
                .single()
                .jsonObject
        assertEquals("2026-07-15T08:59:59", oldRule["until"]?.jsonPrimitive?.content)
        assertEquals(5, oldRule["count"]?.jsonPrimitive?.content?.toInt())
        assertEquals(
            setOf("2026-07-08T09:00:00"),
            plan.oldSeriesChanges
                .getValue("recurrenceOverrides")
                .jsonObject
                .keys,
        )

        assertEquals("new-uid", plan.futureEvent["uid"]?.jsonPrimitive?.content)
        assertEquals("Future standup", plan.futureEvent["title"]?.jsonPrimitive?.content)
        assertEquals("2026-07-15T09:00:00", plan.futureEvent["start"]?.jsonPrimitive?.content)
        val futureRule =
            plan.futureEvent
                .getValue("recurrenceRules")
                .jsonArray
                .single()
                .jsonObject
        assertEquals(3, futureRule["count"]?.jsonPrimitive?.content?.toInt())
        assertFalse("until" in futureRule)
        assertEquals(
            "Later override",
            plan.futureEvent
                .getValue("recurrenceOverrides")
                .jsonObject
                .titleAt("2026-07-22T09:00:00"),
        )
    }

    @Test
    fun `this and future shifts later override keys when the series time moves`() {
        val plan =
            planner.planEdit(
                master = master(),
                occurrenceStart = date("2026-07-15T09:00:00"),
                changes = json("""{"start":"2026-07-15T10:00:00"}"""),
                scope = RecurrenceEditScope.THIS_AND_FUTURE,
                successorUid = "new-uid",
            ) as CalendarMutationPlan.Split

        assertEquals(
            "Later override",
            plan.futureEvent
                .getValue("recurrenceOverrides")
                .jsonObject
                .titleAt("2026-07-22T10:00:00"),
        )
    }

    @Test
    fun `all scope updates the master without occurrence ids`() {
        val plan =
            planner.planEdit(
                master = master(),
                occurrenceStart = date("2026-07-15T09:00:00"),
                changes = json("""{"title":"Every standup"}"""),
                scope = RecurrenceEditScope.ALL,
                successorUid = "unused",
            ) as CalendarMutationPlan.Update

        assertEquals("series-1", plan.eventId)
        assertEquals("Every standup", plan.changes["title"]?.jsonPrimitive?.content)
    }

    @Test
    fun `all scope applies an occurrence time edit as a delta from the master`() {
        val plan =
            planner.planEdit(
                master = master(),
                occurrenceStart = date("2026-07-15T09:00:00"),
                changes = json("""{"start":"2026-07-15T10:30:00"}"""),
                scope = RecurrenceEditScope.ALL,
                successorUid = "unused",
            ) as CalendarMutationPlan.Update

        assertEquals("2026-07-01T10:30:00", plan.changes["start"]?.jsonPrimitive?.content)
        assertEquals(
            setOf("2026-07-08T10:30:00", "2026-07-22T10:30:00"),
            plan.changes
                .getValue("recurrenceOverrides")
                .jsonObject
                .keys,
        )
    }

    @Test
    fun `this scope strips properties RFC 8984 forbids inside overrides`() {
        // The draft mapper always emits @type (and replyTo for meetings);
        // section 4.7.2 forbids both inside a recurrence override patch.
        val plan =
            planner.planEdit(
                master = master(),
                occurrenceStart = date("2026-07-15T09:00:00"),
                changes =
                    json(
                        """
                        {
                          "@type":"Event",
                          "title":"Only this standup",
                          "replyTo":{"imip":"mailto:owner@example.com"},
                          "uid":"draft-uid"
                        }
                        """.trimIndent(),
                    ),
                scope = RecurrenceEditScope.THIS,
                successorUid = "unused",
            ) as CalendarMutationPlan.Update

        val patch =
            plan.changes
                .getValue("recurrenceOverrides")
                .jsonObject
                .getValue("2026-07-15T09:00:00")
                .jsonObject
        assertEquals("Only this standup", patch.getValue("title").jsonPrimitive.content)
        assertFalse("@type" in patch)
        assertFalse("replyTo" in patch)
        assertFalse("uid" in patch)
    }

    @Test
    fun `this scope keeps a cleared property as null inside the override patch`() {
        val plan =
            planner.planEdit(
                master = master(),
                occurrenceStart = date("2026-07-15T09:00:00"),
                changes = json("""{"locations":null}"""),
                scope = RecurrenceEditScope.THIS,
                successorUid = "unused",
            ) as CalendarMutationPlan.Update

        assertSame(
            JsonNull,
            plan.changes
                .getValue("recurrenceOverrides")
                .jsonObject
                .getValue("2026-07-15T09:00:00")
                .jsonObject
                .getValue("locations"),
        )
    }

    @Test
    fun `all scope passes a cleared property through as a top-level null`() {
        val plan =
            planner.planEdit(
                master = master(),
                occurrenceStart = date("2026-07-15T09:00:00"),
                changes = json("""{"title":"Every standup","locations":null}"""),
                scope = RecurrenceEditScope.ALL,
                successorUid = "unused",
            ) as CalendarMutationPlan.Update

        assertSame(JsonNull, plan.changes.getValue("locations"))
    }

    @Test
    fun `split drops cleared properties from the created future event`() {
        // CalendarEvent/set create rejects literal nulls; clearing means the
        // property is simply absent from the successor payload.
        val plan =
            planner.planEdit(
                master = master(),
                occurrenceStart = date("2026-07-15T09:00:00"),
                changes = json("""{"title":"Future standup","locations":null}"""),
                scope = RecurrenceEditScope.THIS_AND_FUTURE,
                successorUid = "new-uid",
            ) as CalendarMutationPlan.Split

        assertFalse("locations" in plan.futureEvent)
        assertEquals("Future standup", plan.futureEvent["title"]?.jsonPrimitive?.content)
    }

    @Test
    fun `deleting this occurrence writes a null recurrence override`() {
        val plan =
            planner.planDelete(
                master = master(),
                occurrenceStart = date("2026-07-15T09:00:00"),
                scope = RecurrenceEditScope.THIS,
            ) as CalendarMutationPlan.Update

        assertSame(
            JsonNull,
            plan.changes
                .getValue("recurrenceOverrides")
                .jsonObject
                .getValue("2026-07-15T09:00:00"),
        )
    }

    @Test
    fun `deleting this and future truncates the master while all destroys it`() {
        val following =
            planner.planDelete(
                master = master(),
                occurrenceStart = date("2026-07-15T09:00:00"),
                scope = RecurrenceEditScope.THIS_AND_FUTURE,
            ) as CalendarMutationPlan.Update
        val all =
            planner.planDelete(
                master = master(),
                occurrenceStart = date("2026-07-15T09:00:00"),
                scope = RecurrenceEditScope.ALL,
            ) as CalendarMutationPlan.Destroy

        assertEquals("series-1", following.eventId)
        assertEquals(
            "2026-07-15T08:59:59",
            following.changes
                .getValue("recurrenceRules")
                .jsonArray
                .single()
                .jsonObject
                .getValue("until")
                .jsonPrimitive
                .content,
        )
        assertEquals("series-1", all.eventId)
    }

    private val planner = RecurrenceMutationPlanner()
}

private fun master(): StoredCalendarEvent = StoredCalendarEvent(
    accountId = "acc-1",
    id = "series-1",
    calendarIds = setOf("cal-1"),
    title = "Standup",
    start = "2026-07-01T09:00:00",
    payloadJson =
        """
        {
          "id": "series-1",
          "uid": "old-uid",
          "calendarIds": {"cal-1": true},
          "title": "Standup",
          "start": "2026-07-01T09:00:00",
          "duration": "PT30M",
          "recurrenceRules": [{"frequency":"weekly","count":5}],
          "recurrenceOverrides": {
            "2026-07-08T09:00:00": {"title":"Earlier override"},
            "2026-07-22T09:00:00": {"title":"Later override"}
          }
        }
        """.trimIndent(),
)

private fun JsonObject.titleAt(key: String): String =
    getValue(key).jsonObject.getValue("title").jsonPrimitive.content

private fun json(value: String): JsonObject = Json.parseToJsonElement(value).jsonObject

private fun date(value: String): LocalDateTime = LocalDateTime.parse(value)
