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

class CalendarApiImportAndAdminTest {
    private lateinit var server: MockWebServer
    private lateinit var client: JmapClient
    private lateinit var importApi: CalendarImportApi
    private lateinit var adminApi: CalendarAdminApi

    @BeforeEach
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = JmapClient(OkHttpClient())
        importApi = CalendarImportApi(client)
        adminApi = CalendarAdminApi(client)
    }

    @AfterEach
    fun tearDown() {
        server.close()
    }

    @Test
    fun `calendar parse accepts one object and normalizes recurrence`() = runTest {
        connect()
        enqueue(
            "CalendarEvent/parse",
            """
            {
              "accountId": "acc-1",
              "parsed": {
                "blob-1": {
                  "uid": "from-ics",
                  "title": "Imported",
                  "start": "2026-07-23T09:00:00",
                  "recurrenceRule": {"frequency":"weekly"}
                }
              }
            }
            """.trimIndent(),
        )

        val parsed = importApi.parseCalendarBlob("blob-1")

        assertEquals(1, parsed.size)
        assertEquals(
            "weekly",
            parsed
                .single()
                .getValue("recurrenceRules")
                .jsonArray
                .single()
                .jsonObject
                .getValue("frequency")
                .jsonPrimitive
                .content,
        )
        assertEquals(
            "blob-1",
            requestArguments().getValue("blobIds").jsonArray.single().jsonPrimitive.content,
        )
    }

    @Test
    fun `batch import assigns the target calendar and singular recurrence`() = runTest {
        connect()
        enqueue(
            "CalendarEvent/set",
            """
            {
              "accountId": "acc-1",
              "created": {
                "event-0": {"id":"imported-1"},
                "event-1": {"id":"imported-2"}
              }
            }
            """.trimIndent(),
        )
        val created = importApi.createEvents(importEvents(), "cal-1")

        assertEquals(
            listOf("imported-1", "imported-2"),
            created.map {
                it["id"]?.jsonPrimitive?.content
            },
        )
        val payloads = requestArguments().getValue("create").jsonObject
        assertTrue(
            payloads
                .getValue("event-0")
                .jsonObject
                .getValue("calendarIds")
                .jsonObject
                .getValue("cal-1")
                .jsonPrimitive
                .content
                .toBoolean(),
        )
        assertFalse("recurrenceRules" in payloads.getValue("event-1").jsonObject)
        assertEquals(
            "daily",
            payloads
                .getValue("event-1")
                .jsonObject
                .getValue("recurrenceRule")
                .jsonObject
                .getValue("frequency")
                .jsonPrimitive
                .content,
        )
    }

    @Test
    fun `calendar admin uses Stalwart default and non-empty delete arguments`() = runTest {
        connect()
        enqueue(
            "Calendar/set",
            """
            {
              "accountId":"acc-1",
              "created":{"new-calendar":{"id":"cal-new"}}
            }
            """.trimIndent(),
        )

        val created = adminApi.createCalendar("Trips", "#0ea5e9")

        assertEquals("cal-new", created.id)
        assertEquals("Trips", created.name)
        assertEquals("#0ea5e9", created.color)
        val createArgs = requestArguments()
        assertFalse(
            "isDefault" in
                createArgs.getValue("create").jsonObject.getValue("new-calendar").jsonObject,
        )

        enqueue("Calendar/set", """{"accountId":"acc-1"}""")
        adminApi.setDefaultCalendar("cal-new")
        assertEquals(
            "cal-new",
            requestArguments().getValue("onSuccessSetIsDefault").jsonPrimitive.content,
        )

        enqueue(
            "Calendar/set",
            """{"accountId":"acc-1","destroyed":["cal-new"]}""",
        )
        adminApi.deleteCalendar("cal-new")
        val deleteArgs = requestArguments()
        assertEquals(
            "cal-new",
            deleteArgs.getValue("destroy").jsonArray.single().jsonPrimitive.content,
        )
        assertTrue(
            deleteArgs.getValue("onDestroyRemoveEvents").jsonPrimitive.content.toBoolean(),
        )
    }

    private suspend fun connect() {
        server.enqueueJson(server.sessionJson())
        client.connect(server.url("/").toString(), Credentials.Basic("user", "pass"))
        server.takeRequest()
    }

    private fun enqueue(method: String, result: String) {
        server.enqueueJson(
            """
            {
              "methodResponses": [["$method", $result, "0"]]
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

    private fun json(value: String): JsonObject = Json.parseToJsonElement(value).jsonObject

    private fun importEvents(): List<JsonObject> = listOf(
        json("""{"uid":"one","title":"One","start":"2026-07-23T09:00:00"}"""),
        json(
            """
                {
                  "uid":"two",
                  "title":"Two",
                  "start":"2026-07-24T09:00:00",
                  "recurrenceRules":[{"frequency":"daily"}]
                }
            """.trimIndent(),
        ),
    )
}
