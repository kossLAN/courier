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
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class EmailDeltaApiTest {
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
    fun `email delta sync batches query changes object changes and changed gets`() = runTest {
        connect()
        server.enqueueJson(fixture("email-query-changes.json"))

        val result =
            requireNotNull(
                api.syncEmailDeltas(
                    mailboxId = "inbox",
                    sinceQueryState = "query-1",
                    sinceEmailState = "email-1",
                ),
            )

        assertEquals("query-2", result.newQueryState)
        assertEquals(listOf(EmailQueryChange("e3", 0)), result.added)
        assertEquals(listOf("e0"), result.removed)
        assertEquals(listOf("e3", "e2"), result.changedEmails.map(EmailDto::id))
        assertEquals("email-2", result.newEmailState)
        val calls = requestCalls()
        val queryChangesArguments = calls[0].jsonArray[1].jsonObject
        assertEquals(
            true,
            queryChangesArguments
                .getValue("calculateTotal")
                .jsonPrimitive
                .content
                .toBoolean(),
        )
        assertEquals(
            listOf(
                "Email/queryChanges",
                "Email/get",
                "Email/changes",
                "Email/get",
                "Email/get",
            ),
            calls.map { it.jsonArray[0].jsonPrimitive.content },
        )
        assertTrue(
            calls[1]
                .jsonArray[1]
                .jsonObject
                .containsKey("#ids"),
        )
    }

    @Test
    fun `emailQueryChanges cannotCalculateChanges falls back to full query`() = runTest {
        connect()
        server.enqueueJson(fixture("email-query-changes-cannot-calculate.json"))

        val result =
            api.syncEmailDeltas(
                mailboxId = "inbox",
                sinceQueryState = "expired-query",
                sinceEmailState = "email-1",
            )

        assertNull(result)
    }

    @Test
    fun `email mutations send full-state replacements`() = runTest {
        connect()
        repeat(2) {
            server.enqueueJson(
                """
                {
                  "methodResponses": [["Email/set", {
                    "accountId": "acc-1",
                    "oldState": "email-1",
                    "newState": "email-2",
                    "updated": {"e1": null}
                  }, "0"]]
                }
                """.trimIndent(),
            )
        }

        api.setKeywords("e1", setOf("\$seen", "\$flagged"))
        val keywordUpdate =
            requestCalls()
                .single()
                .jsonArray[1]
                .jsonObject
                .getValue("update")
                .jsonObject
                .getValue("e1")
                .jsonObject
                .getValue("keywords")
                .jsonObject
        api.setMailboxes("e1", setOf("archive"))
        val mailboxUpdate =
            requestCalls()
                .single()
                .jsonArray[1]
                .jsonObject
                .getValue("update")
                .jsonObject
                .getValue("e1")
                .jsonObject
                .getValue("mailboxIds")
                .jsonObject

        assertEquals(setOf("\$seen", "\$flagged"), keywordUpdate.keys)
        assertEquals(setOf("archive"), mailboxUpdate.keys)
    }

    private suspend fun connect() {
        server.enqueueJson(server.sessionJson())
        client.connect(server.url("/").toString(), Credentials.Basic("user", "pass"))
        server.takeRequest()
    }

    private fun requestCalls() = Json
        .parseToJsonElement(server.takeRequest().body?.utf8().orEmpty())
        .jsonObject
        .getValue("methodCalls")
        .jsonArray

    private fun fixture(name: String): String =
        requireNotNull(javaClass.getResource("/stalwart/$name")).readText()
}
