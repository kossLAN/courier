package dev.kosslan.mail.core.data.push

import dev.kosslan.mail.core.common.Clock
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class DefaultPushRelayTest {
    private lateinit var server: MockWebServer
    private lateinit var relay: DefaultPushRelay

    @BeforeEach
    fun setUp() {
        server = MockWebServer()
        server.start()
        relay =
            DefaultPushRelay(
                httpClient = OkHttpClient(),
                clock = Clock { NOW },
                delay = {},
            )
    }

    @AfterEach
    fun tearDown() {
        server.close()
    }

    @Test
    fun `registers the FCM token using the RN relay wire shape`() = runTest {
        server.enqueue(MockResponse(body = """{"ok":true}"""))

        relay.register(baseUrl(), DCID, "token-1", "Alice")

        val request = server.takeRequest()
        val body = Json.parseToJsonElement(request.body?.utf8().orEmpty()).jsonObject
        assertEquals("POST", request.method)
        assertEquals("/api/push/register", request.url.encodedPath)
        assertEquals(DCID, body.getValue("subscriptionId").jsonPrimitive.content)
        assertEquals("token-1", body.getValue("fcmToken").jsonPrimitive.content)
        assertEquals("Alice", body.getValue("accountLabel").jsonPrimitive.content)
    }

    @Test
    fun `reports only explicit inactive relay records as dead`() = runTest {
        server.enqueue(MockResponse(body = """{"active":false}"""))
        server.enqueue(MockResponse(body = """{"active":true}"""))
        server.enqueue(MockResponse(code = 404))

        assertEquals(RelayActivity.INACTIVE, relay.activity(baseUrl(), "dead"))
        assertEquals(RelayActivity.ACTIVE, relay.activity(baseUrl(), "live"))
        assertEquals(RelayActivity.UNKNOWN, relay.activity(baseUrl(), "unknown"))
    }

    @Test
    fun `polls until the relay receives a Stalwart verification code`() = runTest {
        server.enqueue(MockResponse(code = 404))
        server.enqueue(MockResponse(body = """{"verificationCode":null}"""))
        server.enqueue(MockResponse(body = """{"verificationCode":"CODE-1"}"""))

        val code = relay.awaitVerificationCode(baseUrl(), DCID)

        assertEquals("CODE-1", code)
        assertEquals(3, server.requestCount)
    }

    @Test
    fun `deregisters only the addressed device client id`() = runTest {
        server.enqueue(MockResponse(code = 204))

        relay.deregister(baseUrl(), "device / one")

        val request = server.takeRequest()
        assertEquals("DELETE", request.method)
        assertEquals("/api/push/register/device%20%2F%20one", request.url.encodedPath)
    }

    private fun baseUrl(): String = server.url("/").toString().trimEnd('/')
}

private const val DCID = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
private const val NOW = 1_700_000_000_000L
