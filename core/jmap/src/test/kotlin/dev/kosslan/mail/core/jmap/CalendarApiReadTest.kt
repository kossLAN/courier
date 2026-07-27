package dev.kosslan.mail.core.jmap

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class CalendarApiReadTest {
    private lateinit var server: MockWebServer
    private lateinit var client: JmapClient
    private lateinit var api: CalendarApi

    @BeforeEach
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = JmapClient(OkHttpClient())
        api = CalendarApi(client, deviceTimeZone = { "America/New_York" })
    }

    @AfterEach
    fun tearDown() {
        server.close()
    }

    @Test
    fun `should fetch calendars`() = runTest {
        connect()
        server.enqueueJson(
            """
            {
              "methodResponses": [["Calendar/get", {
                "accountId": "acc-1",
                "state": "calendar-state",
                "list": [{"id": "cal-1", "name": "Personal", "color": "#3b82f6"}]
              }, "0"]]
            }
            """.trimIndent(),
        )

        val result = api.getCalendars()

        assertEquals(listOf("cal-1"), result.list.map(CalendarDto::id))
        assertEquals("calendar-state", result.state)
        assertEquals("Calendar/get", requestMethod())
    }

    @Test
    fun `should filter via singular inCalendar conditions (Stalwart-compatible)`() = runTest {
        connect()
        enqueueQuery("""["ev1", "ev2"]""")

        val result = api.queryEvents(listOf("cal-1"))

        assertEquals(listOf("ev1", "ev2"), result.ids)
        val arguments = requestArguments()
        assertEquals(
            "cal-1",
            arguments.getValue("filter").jsonObject["inCalendar"]?.jsonPrimitive?.content,
        )
        assertEquals("acc-1", arguments["accountId"]?.jsonPrimitive?.content)
        assertEquals("America/New_York", arguments["timeZone"]?.jsonPrimitive?.content)
        assertFalse("after" in arguments)
        assertFalse("before" in arguments)
    }

    @Test
    fun `should OR multiple calendars and respect the target account`() = runTest {
        connect()
        enqueueQuery("[]", accountId = "acc-shared")

        api.queryEvents(listOf("cal-1", "cal-2"), accountId = "acc-shared")

        val arguments = requestArguments()
        val filter = arguments.getValue("filter").jsonObject
        assertEquals("OR", filter["operator"]?.jsonPrimitive?.content)
        assertEquals(
            listOf("cal-1", "cal-2"),
            filter
                .getValue("conditions")
                .jsonArray
                .map { it.jsonObject.getValue("inCalendar").jsonPrimitive.content },
        )
        assertEquals("acc-shared", arguments["accountId"]?.jsonPrimitive?.content)
    }

    @Test
    fun `should omit the filter when no calendars are given`() = runTest {
        connect()
        enqueueQuery("[]")

        api.queryEvents(emptyList())

        assertFalse("filter" in requestArguments())
    }

    @Test
    fun `should fetch events by id with singular JSCalendar 2_0 recurrence properties`() = runTest {
        connect()
        enqueueEventGet(
            """
                [{
                  "id": "ev1",
                  "title": "Meeting",
                  "start": "2026-03-29T10:00:00"
                }]
            """.trimIndent(),
        )

        val result = api.getEvents(listOf("ev1"))

        assertEquals("Meeting", result.list.single()["title"]?.jsonPrimitive?.content)
        val arguments = requestArguments()
        val properties =
            arguments.getValue("properties").jsonArray.map { it.jsonPrimitive.content }
        assertTrue("title" in properties)
        assertTrue("start" in properties)
        assertTrue("recurrenceRule" in properties)
        assertTrue("excludedRecurrenceRule" in properties)
        assertFalse("recurrenceRules" in properties)
        assertFalse("excludedRecurrenceRules" in properties)
        assertEquals("America/New_York", arguments["timeZone"]?.jsonPrimitive?.content)
    }

    @Test
    fun `should normalize a singular recurrenceRule object to the plural array form`() = runTest {
        connect()
        enqueueEventGet(
            """
                [{
                  "id": "ev1",
                  "title": "Every 5 weeks",
                  "start": "2026-03-02T10:00:00",
                  "recurrenceRule": {
                    "@type": "RecurrenceRule",
                    "frequency": "weekly",
                    "interval": 5
                  },
                  "excludedRecurrenceRule": {"frequency": "weekly", "interval": 10}
                }]
            """.trimIndent(),
        )

        val event = api.getEvents(listOf("ev1")).list.single()

        assertEquals(
            5,
            event
                .getValue("recurrenceRules")
                .jsonArray
                .single()
                .jsonObject
                .getValue("interval")
                .jsonPrimitive
                .content
                .toInt(),
        )
        assertFalse("recurrenceRule" in event)
        assertFalse("excludedRecurrenceRule" in event)
    }

    @Test
    fun `should keep an array-valued recurrenceRule as-is (JMAP-created events)`() = runTest {
        connect()
        enqueueEventGet(
            """
            [{
              "id": "ev1",
              "title": "Weekly",
              "start": "2026-03-02T10:00:00",
              "recurrenceRule": [{"frequency": "weekly", "interval": 2}]
            }]
            """.trimIndent(),
        )

        val event = api.getEvents(listOf("ev1")).list.single()

        assertEquals(
            2,
            event
                .getValue("recurrenceRules")
                .jsonArray
                .single()
                .jsonObject
                .getValue("interval")
                .jsonPrimitive
                .content
                .toInt(),
        )
    }

    @Test
    fun `should batch event gets at the server maxObjectsInGet limit`() = runTest {
        connect(maxObjectsInGet = 2)
        enqueueEventGet(
            """[
              {"id":"ev1","start":"2026-07-01T09:00:00"},
              {"id":"ev2","start":"2026-07-02T09:00:00"}
            ]""",
        )
        enqueueEventGet("""[{"id":"ev3","start":"2026-07-03T09:00:00"}]""")

        val result = api.getEvents(listOf("ev1", "ev2", "ev3"))

        assertEquals(listOf("ev1", "ev2", "ev3"), result.list.map { it.id() })
        assertEquals(listOf("ev1", "ev2"), requestArguments().ids())
        assertEquals(listOf("ev3"), requestArguments().ids())
    }

    private suspend fun connect(maxObjectsInGet: Int = 500) {
        server.enqueueJson(server.sessionJson(maxObjectsInGet = maxObjectsInGet))
        client.connect(server.url("/").toString(), Credentials.Basic("user", "pass"))
        server.takeRequest()
    }

    private fun enqueueQuery(ids: String, accountId: String = "acc-1") {
        server.enqueueJson(
            """
            {
              "methodResponses": [["CalendarEvent/query", {
                "accountId": "$accountId",
                "queryState": "query-state",
                "canCalculateChanges": false,
                "position": 0,
                "ids": $ids,
                "total": 2
              }, "0"]]
            }
            """.trimIndent(),
        )
    }

    private fun enqueueEventGet(events: String) {
        server.enqueueJson(
            """
            {
              "methodResponses": [["CalendarEvent/get", {
                "accountId": "acc-1",
                "state": "event-state",
                "list": $events
              }, "0"]]
            }
            """.trimIndent(),
        )
    }

    private fun requestMethod(): String = requestEnvelope()
        .getValue("methodCalls")
        .jsonArray
        .single()
        .jsonArray
        .first()
        .jsonPrimitive
        .content

    private fun requestArguments() = requestEnvelope()
        .getValue("methodCalls")
        .jsonArray
        .single()
        .jsonArray[1]
        .jsonObject

    private fun requestEnvelope() = Json
        .parseToJsonElement(server.takeRequest().body?.utf8().orEmpty())
        .jsonObject
}

private fun JsonObject.id(): String = getValue("id").jsonPrimitive.content

private fun JsonObject.ids(): List<String> =
    getValue("ids").jsonArray.map { it.jsonPrimitive.content }
