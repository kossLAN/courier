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
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class MailboxDeltaApiTest {
    private lateinit var server: MockWebServer
    private lateinit var client: JmapClient
    private lateinit var api: MailApi

    @BeforeEach
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = JmapClient(OkHttpClient())
        api = MailApi(client)
    }

    @AfterEach
    fun tearDown() {
        server.close()
    }

    @Test
    fun `mailbox delta batches changes and changed object gets`() = runTest {
        connect()
        server.enqueueJson(
            """
            {
              "methodResponses": [
                ["Mailbox/changes", {
                  "accountId": "acc-1",
                  "oldState": "mailbox-1",
                  "newState": "mailbox-2",
                  "hasMoreChanges": false,
                  "created": ["archive"],
                  "updated": ["inbox"],
                  "destroyed": ["old"]
                }, "0"],
                ["Mailbox/get", {
                  "accountId": "acc-1",
                  "state": "mailbox-2",
                  "list": [{"id": "archive", "name": "Archive"}],
                  "notFound": []
                }, "1"],
                ["Mailbox/get", {
                  "accountId": "acc-1",
                  "state": "mailbox-2",
                  "list": [{"id": "inbox", "name": "Inbox", "role": "inbox"}],
                  "notFound": []
                }, "2"]
              ]
            }
            """.trimIndent(),
        )

        val result = requireNotNull(api.syncMailboxDeltas("mailbox-1"))

        assertEquals(listOf("archive", "inbox"), result.changed.map(MailboxDto::id))
        assertEquals(listOf("old"), result.destroyed)
        assertEquals("mailbox-2", result.newState)
        val calls = requestCalls()
        assertEquals(
            listOf("Mailbox/changes", "Mailbox/get", "Mailbox/get"),
            calls.map { it.jsonArray[0].jsonPrimitive.content },
        )
        assertTrue(calls[1].jsonArray[1].jsonObject.containsKey("#ids"))
        assertTrue(calls[2].jsonArray[1].jsonObject.containsKey("#ids"))
    }

    private suspend fun connect() {
        server.enqueueJson(server.sessionJson())
        client.connect(
            server.url("/").toString(),
            Credentials.Basic("user", "pass"),
        )
        server.takeRequest()
    }

    private fun requestCalls() =
        Json.parseToJsonElement(requireNotNull(server.takeRequest().body).utf8())
            .jsonObject
            .getValue("methodCalls")
            .jsonArray
}
