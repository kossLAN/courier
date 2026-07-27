package dev.kosslan.mail.core.jmap

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class CalendarApiWriteTest {
    private lateinit var server: MockWebServer
    private lateinit var client: JmapClient
    private lateinit var api: CalendarApi

    @BeforeEach
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = JmapClient(OkHttpClient())
        api = CalendarApi(client)
    }

    @AfterEach
    fun tearDown() {
        server.close()
    }

    @Test
    fun `should create an event in the specified calendar`() = runTest {
        connect()
        enqueueCreated("""{"id":"ev-new","title":"Lunch","calendarIds":{"cal-1":true}}""")
        val event =
            jsonObject(
                """
                {
                  "title": "Lunch",
                  "start": "2026-03-30T12:00:00",
                  "duration": "PT1H"
                }
                """.trimIndent(),
            )

        val result = api.createEvent(event, "cal-1")

        assertEquals("ev-new", result["id"]?.jsonPrimitive?.content)
        assertEquals("PT1H", result["duration"]?.jsonPrimitive?.content)
        val sent =
            requestArguments()
                .getValue("create")
                .jsonObject
                .getValue("new-event")
                .jsonObject
        assertEquals(
            true,
            sent
                .getValue("calendarIds")
                .jsonObject
                .getValue("cal-1")
                .jsonPrimitive
                .content
                .toBoolean(),
        )
    }

    @Test
    fun `should send recurrence as a singular cleaned object`() = runTest {
        connect()
        enqueueCreated("""{"id":"ev-new"}""")
        val event =
            jsonObject(
                """
                {
                  "title": "Series",
                  "start": "2026-03-30T12:00:00",
                  "recurrenceRules": [
                    {"frequency": "weekly", "interval": 5, "until": null}
                  ]
                }
                """.trimIndent(),
            )

        val result = api.createEvent(event, "cal-1")

        val sent =
            requestArguments()
                .getValue("create")
                .jsonObject
                .getValue("new-event")
                .jsonObject
        assertEquals(
            jsonObject("""{"frequency":"weekly","interval":5}"""),
            sent.getValue("recurrenceRule").jsonObject,
        )
        assertFalse("recurrenceRules" in sent)
        assertEquals(
            "weekly",
            result
                .getValue("recurrenceRules")
                .jsonArray
                .single()
                .jsonObject
                .getValue("frequency")
                .jsonPrimitive
                .content,
        )
    }

    @Test
    fun `should update event fields`() = runTest {
        connect()
        enqueueSet(""""updated":{"ev1":null}""")

        api.updateEvent("ev1", jsonObject("""{"title":"Updated Meeting"}"""))

        assertEquals(
            jsonObject("""{"ev1":{"title":"Updated Meeting"}}"""),
            requestArguments().getValue("update").jsonObject,
        )
    }

    @Test
    fun `should convert recurrenceRules updates to the singular property`() = runTest {
        connect()
        enqueueSet(""""updated":{"ev1":null}""")
        api.updateEvent(
            "ev1",
            jsonObject("""{"recurrenceRules":[{"frequency":"monthly"}]}"""),
        )
        val recurrence =
            requestArguments()
                .getValue("update")
                .jsonObject
                .getValue("ev1")
                .jsonObject
                .getValue("recurrenceRule")
                .jsonObject
        assertEquals("monthly", recurrence["frequency"]?.jsonPrimitive?.content)

        enqueueSet(""""updated":{"ev1":null}""")
        api.updateEvent("ev1", jsonObject("""{"recurrenceRules":[]}"""))
        val removed =
            requestArguments()
                .getValue("update")
                .jsonObject
                .getValue("ev1")
                .jsonObject
        assertSame(JsonNull, removed.getValue("recurrenceRule"))
    }

    @Test
    fun `should destroy events by ids`() = runTest {
        connect()
        enqueueSet(""""destroyed":["ev1"]""")

        api.deleteEvents(listOf("ev1"))

        assertEquals(
            "ev1",
            requestArguments()
                .getValue("destroy")
                .jsonArray
                .single()
                .jsonPrimitive
                .content,
        )
    }

    @Test
    fun `this and future split updates the master and creates its successor atomically`() =
        runTest {
            connect()
            enqueueSet(""""updated":{"series-1":null},"created":{"future":{"id":"series-2"}}""")
            val created =
                api.splitRecurringEvent(
                    eventId = "series-1",
                    oldSeriesChanges =
                        jsonObject(
                            """{"recurrenceRules":[{"frequency":"weekly","until":"2026-08-05T08:59:59"}]}""",
                        ),
                    futureEvent = futureSeries(),
                    calendarId = "cal-1",
                    sendSchedulingMessages = true,
                )

            assertEquals("series-2", created["id"]?.jsonPrimitive?.content)
            val arguments = requestArguments()
            assertEquals(
                "2026-08-05T08:59:59",
                arguments
                    .getValue("update")
                    .jsonObject
                    .getValue("series-1")
                    .jsonObject
                    .getValue("recurrenceRule")
                    .jsonObject
                    .getValue("until")
                    .jsonPrimitive
                    .content,
            )
            val sentFuture =
                arguments
                    .getValue("create")
                    .jsonObject
                    .getValue("future")
                    .jsonObject
            assertEquals(
                true,
                sentFuture
                    .getValue("calendarIds")
                    .jsonObject
                    .getValue("cal-1")
                    .jsonPrimitive
                    .content
                    .toBoolean(),
            )
            assertFalse("recurrenceRules" in sentFuture)
            assertEquals(
                true,
                arguments.getValue("sendSchedulingMessages").jsonPrimitive.content.toBoolean(),
            )
        }

    @Test
    fun `RSVP escapes the participant id and requests scheduling messages`() = runTest {
        connect()
        enqueueSet(""""updated":{"ev1":null}""")

        api.rsvpEvent(
            eventId = "ev1",
            participantId = "mailto:me~work@example.com",
            status = ParticipationStatus.ACCEPTED,
        )

        val arguments = requestArguments()
        assertEquals(
            "accepted",
            arguments
                .getValue("update")
                .jsonObject
                .getValue("ev1")
                .jsonObject
                .getValue(
                    "participants/mailto:me~0work@example.com/participationStatus",
                ).jsonPrimitive
                .content,
        )
        assertEquals(
            true,
            arguments.getValue("sendSchedulingMessages").jsonPrimitive.content.toBoolean(),
        )
    }

    private suspend fun connect() {
        server.enqueueJson(server.sessionJson())
        client.connect(server.url("/").toString(), Credentials.Basic("user", "pass"))
        server.takeRequest()
    }

    private fun enqueueCreated(created: String) {
        enqueueSet(""""created":{"new-event":$created}""")
    }

    private fun enqueueSet(result: String) {
        server.enqueueJson(
            """
            {
              "methodResponses": [["CalendarEvent/set", {
                "accountId": "acc-1",
                "oldState": "old",
                "newState": "new",
                $result
              }, "0"]]
            }
            """.trimIndent(),
        )
    }

    private fun requestArguments(): JsonObject = Json
        .parseToJsonElement(server.takeRequest().body?.utf8().orEmpty())
        .jsonObject
        .getValue("methodCalls")
        .jsonArray
        .single()
        .jsonArray[1]
        .jsonObject

    private fun jsonObject(value: String): JsonObject = Json.parseToJsonElement(value).jsonObject

    private fun futureSeries(): JsonObject = jsonObject(
        """
            {
              "uid":"future-uid",
              "title":"Moved standup",
              "start":"2026-08-05T10:00:00",
              "recurrenceRules":[{"frequency":"weekly"}]
            }
        """.trimIndent(),
    )
}
