package dev.kosslan.mail.core.jmap

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class MailApiReadTest {
    private lateinit var server: MockWebServer
    private lateinit var client: JmapClient
    private lateinit var api: MailApi
    private lateinit var stateApi: MailStateApi

    @BeforeEach
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = JmapClient(OkHttpClient())
        api = MailApi(client)
        stateApi = MailStateApi(client)
    }

    @AfterEach
    fun tearDown() {
        server.close()
    }

    @Test
    fun `should fetch all mailboxes`() = runTest {
        connect()
        server.enqueueJson(
            """
            {
              "methodResponses": [["Mailbox/get", {
                "accountId": "acc-1",
                "state": "mailbox-state",
                "list": [
                  {
                    "id": "mb-1",
                    "name": "Inbox",
                    "role": "inbox",
                    "totalEmails": 10,
                    "unreadEmails": 3,
                    "totalThreads": 9,
                    "unreadThreads": 2,
                    "myRights": {"mayReadItems": true}
                  },
                  {
                    "id": "mb-2",
                    "name": "Sent",
                    "role": "sent",
                    "totalEmails": 5,
                    "unreadEmails": 0,
                    "totalThreads": 5,
                    "unreadThreads": 0,
                    "myRights": {"mayReadItems": true}
                  }
                ],
                "notFound": []
              }, "0"]]
            }
            """.trimIndent(),
        )

        val result = api.getMailboxes()

        assertEquals(listOf("mb-1", "mb-2"), result.list.map(MailboxDto::id))
        assertEquals("mailbox-state", result.state)
        assertEquals("Mailbox/get", requestMethod())
    }

    @Test
    fun `should batch lightweight mail state tokens`() = runTest {
        connect()
        server.enqueueJson(
            """
            {
              "methodResponses": [
                ["Mailbox/get", {
                  "accountId": "acc-1",
                  "state": "mailbox-state-2",
                  "list": [],
                  "notFound": []
                }, "0"],
                ["Email/get", {
                  "accountId": "acc-1",
                  "state": "email-state-3",
                  "list": [],
                  "notFound": []
                }, "1"]
              ]
            }
            """.trimIndent(),
        )

        val result = stateApi.getStateTokens()

        assertEquals(MailStateTokens("mailbox-state-2", "email-state-3"), result)
        val calls = requestEnvelope().getValue("methodCalls").jsonArray
        assertEquals(
            listOf("Mailbox/get", "Email/get"),
            calls.map {
                it.jsonArray[0].jsonPrimitive.content
            },
        )
        calls.forEach { call ->
            assertEquals(0, call.jsonArray[1].jsonObject.getValue("ids").jsonArray.size)
        }
    }

    @Test
    fun `should query emails with default options`() = runTest {
        connect()
        enqueueQuery("""["e1", "e2"]""", total = 2)

        val result = api.queryEmails("mb-1")

        assertEquals(listOf("e1", "e2"), result.ids)
        assertEquals(2, result.total)
        val arguments = requestArguments()
        assertEquals(
            "mb-1",
            arguments.getValue("filter").jsonObject["inMailbox"]?.jsonPrimitive?.content,
        )
        assertEquals(50, arguments.getValue("limit").jsonPrimitive.content.toInt())
        assertEquals(0, arguments.getValue("position").jsonPrimitive.content.toInt())
        assertEquals(true, arguments.getValue("calculateTotal").jsonPrimitive.content.toBoolean())
    }

    @Test
    fun `should support custom sort and limit`() = runTest {
        connect()
        enqueueQuery("""["e1"]""", total = 1)

        api.queryEmails(
            mailboxId = "mb-1",
            options =
                EmailQueryOptions(
                    limit = 10,
                    sort = listOf(EmailComparator(property = "subject", isAscending = true)),
                ),
        )

        val arguments = requestArguments()
        assertEquals(10, arguments.getValue("limit").jsonPrimitive.content.toInt())
        val sort = arguments.getValue("sort").jsonArray.single().jsonObject
        assertEquals("subject", sort["property"]?.jsonPrimitive?.content)
        assertTrue(sort["isAscending"]?.jsonPrimitive?.content.toBoolean())
    }

    @Test
    fun `should merge additional filter options`() = runTest {
        connect()
        enqueueQuery("[]", total = 0)

        api.queryEmails(
            mailboxId = "mb-1",
            options =
                EmailQueryOptions(
                    filter = EmailFilter.Condition(hasKeyword = "\$flagged"),
                ),
        )

        val filter = requestArguments().getValue("filter").jsonObject
        assertEquals("mb-1", filter["inMailbox"]?.jsonPrimitive?.content)
        assertEquals("\$flagged", filter["hasKeyword"]?.jsonPrimitive?.content)
    }

    @Test
    fun `should AND-wrap a FilterOperator instead of spreading it`() = runTest {
        connect()
        enqueueQuery("[]", total = 0)
        val nested =
            EmailFilter.Operator(
                operator = FilterOperator.AND,
                conditions =
                    listOf(
                        EmailFilter.Condition(inMailbox = "mb-1"),
                        EmailFilter.Condition(notKeyword = "\$seen"),
                    ),
            )

        api.queryEmails(
            mailboxId = "mb-1",
            options = EmailQueryOptions(filter = nested),
        )

        val filter = requestArguments().getValue("filter").jsonObject
        assertEquals("AND", filter["operator"]?.jsonPrimitive?.content)
        val conditions = filter.getValue("conditions").jsonArray
        assertEquals("mb-1", conditions.first().jsonObject["inMailbox"]?.jsonPrimitive?.content)
        assertEquals("AND", conditions.last().jsonObject["operator"]?.jsonPrimitive?.content)
    }

    @Test
    fun `should fetch emails by id with list properties`() = runTest {
        connect()
        server.enqueueJson(emailGetResponse(full = false))

        val result = api.getEmails(listOf("e1"))

        assertEquals("Test", result.list.single().subject)
        assertNull(result.list.single().cc)
        val arguments = requestArguments()
        assertEquals("e1", arguments.getValue("ids").jsonArray.single().jsonPrimitive.content)
        val properties = arguments.getValue("properties").jsonArray.map { it.jsonPrimitive.content }
        assertTrue("subject" in properties)
        assertTrue("preview" in properties)
        assertFalse("bodyStructure" in properties)
    }

    @Test
    fun `should fetch full email with body values`() = runTest {
        connect()
        server.enqueueJson(emailGetResponse(full = true))

        val result = api.getFullEmail("e1")

        assertEquals("html", result.htmlBody.single().partId)
        assertEquals(listOf("message-1@example.com"), result.messageId)
        assertEquals(listOf("message-0@example.com"), result.references)
        val arguments = requestArguments()
        assertTrue(arguments.getValue("fetchHTMLBodyValues").jsonPrimitive.content.toBoolean())
        assertTrue(arguments.getValue("fetchTextBodyValues").jsonPrimitive.content.toBoolean())
        assertTrue(arguments.getValue("fetchAllBodyValues").jsonPrimitive.content.toBoolean())
        assertEquals(512_000, arguments.getValue("maxBodyValueBytes").jsonPrimitive.content.toInt())
        val properties = arguments.getValue("properties").jsonArray.map { it.jsonPrimitive.content }
        assertTrue("bodyStructure" in properties)
        assertTrue("messageId" in properties)
        assertTrue("references" in properties)
    }

    // RFC 8620 5.1 fails a whole Foo/get on one unknown property, so asking for
    // Message-ID through the optional `header:...:asText` form cost every body
    // on servers that only implement the mandatory parsed properties.
    @Test
    fun `should never request message ids through the optional header text form`() = runTest {
        connect()
        server.enqueueJson(emailGetResponse(full = true))

        api.getFullEmail("e1")

        val properties = requestArguments()
            .getValue("properties")
            .jsonArray
            .map { it.jsonPrimitive.content }
        assertTrue(properties.none { it.startsWith("header:") }, "requested $properties")
    }

    @Test
    fun `should fetch thread by id`() = runTest {
        connect()
        server.enqueueJson(
            """
            {
              "methodResponses": [["Thread/get", {
                "accountId": "acc-1",
                "state": "thread-state",
                "list": [{"id": "t1", "emailIds": ["e1", "e2"]}],
                "notFound": []
              }, "0"]]
            }
            """.trimIndent(),
        )

        val result = api.getThread("t1")

        assertEquals(listOf("e1", "e2"), result.emailIds)
    }

    private suspend fun connect() {
        server.enqueueJson(server.sessionJson())
        client.connect(
            server.url("/").toString(),
            Credentials.Basic("user", "pass"),
        )
        server.takeRequest()
    }

    private fun enqueueQuery(ids: String, total: Int) {
        server.enqueueJson(
            """
            {
              "methodResponses": [["Email/query", {
                "accountId": "acc-1",
                "queryState": "query-state",
                "canCalculateChanges": true,
                "position": 0,
                "ids": $ids,
                "total": $total,
                "limit": 50
              }, "0"]]
            }
            """.trimIndent(),
        )
    }

    private fun emailGetResponse(full: Boolean): String {
        val fullProperties =
            if (full) {
                """,
                "htmlBody": [{"partId": "html", "type": "text/html"}],
                "bodyValues": {"html": {"value": "<p>Body</p>"}},
                "messageId": ["message-1@example.com"],
                "references": ["message-0@example.com"]
                """
            } else {
                ""
            }
        return """
            {
              "methodResponses": [["Email/get", {
                "accountId": "acc-1",
                "state": "email-state",
                "list": [{
                  "id": "e1",
                  "threadId": "t1",
                  "mailboxIds": {"mb-1": true},
                  "keywords": {"${"$"}seen": true},
                  "size": 123,
                  "receivedAt": "2026-05-30T12:00:00Z",
                  "cc": null,
                  "subject": "Test",
                  "preview": "Preview",
                  "hasAttachment": false
                  $fullProperties
                }],
                "notFound": []
              }, "0"]]
            }
        """.trimIndent()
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
