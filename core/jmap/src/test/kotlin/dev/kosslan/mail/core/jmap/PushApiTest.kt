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
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class PushApiTest {
    private lateinit var server: MockWebServer
    private lateinit var client: JmapClient
    private lateinit var api: PushApi

    @BeforeEach
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = JmapClient(OkHttpClient())
        api = PushApi(client)
    }

    @AfterEach
    fun tearDown() {
        server.close()
    }

    @Test
    fun `should list push subscriptions`() = runTest {
        connect()
        server.enqueueJson(
            """
            {
              "methodResponses": [["PushSubscription/get", {
                "list": [{
                  "id": "push-1",
                  "deviceClientId": "device-1",
                  "expires": "2026-10-21T00:00:00Z",
                  "types": ["Email", "Mailbox"]
                }]
              }, "0"]]
            }
            """.trimIndent(),
        )

        val subscriptions = api.listSubscriptions()

        assertEquals(listOf("push-1"), subscriptions.map(PushSubscriptionDto::id))
        assertEquals(listOf("Email", "Mailbox"), subscriptions.single().types)
        assertEquals("PushSubscription/get", requestMethod())
    }

    @Test
    fun `should create a push subscription with relay url types and expiry`() = runTest {
        connect()
        server.enqueueJson(
            """
            {
              "methodResponses": [["PushSubscription/set", {
                "created": {"new-push": {"id": "push-new"}}
              }, "0"]]
            }
            """.trimIndent(),
        )

        val id =
            api.createSubscription(
                deviceClientId = "device-1",
                url = "https://relay.example/api/push/jmap/device-1",
                types = listOf("Email", "EmailDelivery", "Mailbox"),
                expires = "2026-10-21T00:00:00Z",
            )

        val created =
            requestArguments()
                .getValue("create")
                .jsonObject
                .getValue("new-push")
                .jsonObject
        assertEquals("push-new", id)
        assertEquals("device-1", created["deviceClientId"]?.jsonPrimitive?.content)
        assertEquals(
            "https://relay.example/api/push/jmap/device-1",
            created["url"]?.jsonPrimitive?.content,
        )
        assertEquals(3, created.getValue("types").jsonArray.size)
    }

    @Test
    fun `should update expiry and report a rejected update`() = runTest {
        connect()
        server.enqueueJson(
            """{"methodResponses":[["PushSubscription/set",{"updated":{"push-1":null}},"0"]]}""",
        )
        assertTrue(api.updateSubscription("push-1", expires = "2026-10-21T00:00:00Z"))
        server.takeRequest()

        server.enqueueJson(
            """
            {
              "methodResponses": [["PushSubscription/set", {
                "notUpdated": {"push-1": {"type": "notFound"}}
              }, "0"]]
            }
            """.trimIndent(),
        )
        assertFalse(api.updateSubscription("push-1", expires = "2026-10-21T00:00:00Z"))
    }

    @Test
    fun `should verify and destroy a push subscription`() = runTest {
        connect()
        server.enqueueJson(
            """{"methodResponses":[["PushSubscription/set",{"updated":{"push-1":null}},"0"]]}""",
        )

        api.verifySubscription("push-1", "CODE")

        val patch =
            requestArguments()
                .getValue("update")
                .jsonObject
                .getValue("push-1")
                .jsonObject
        assertEquals("CODE", patch["verificationCode"]?.jsonPrimitive?.content)

        server.enqueueJson(
            """{"methodResponses":[["PushSubscription/set",{"destroyed":["push-1"]},"0"]]}""",
        )
        api.destroySubscription("push-1")
        assertEquals(
            "push-1",
            requestArguments().getValue("destroy").jsonArray.single().jsonPrimitive.content,
        )
    }

    private suspend fun connect() {
        server.enqueueJson(server.sessionJson())
        client.connect(server.url("/").toString(), Credentials.Basic("user", "pass"))
        server.takeRequest()
    }

    private fun requestMethod(): String = requestEnvelope()
        .getValue("methodCalls")
        .jsonArray
        .single()
        .jsonArray[0]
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
