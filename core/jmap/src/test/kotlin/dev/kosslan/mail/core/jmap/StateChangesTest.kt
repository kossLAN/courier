package dev.kosslan.mail.core.jmap

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.Credentials
import okhttp3.OkHttpClient
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class StateChangesTest {
    private lateinit var server: MockWebServer
    private lateinit var client: JmapClient

    @BeforeEach
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = JmapClient(OkHttpClient())
    }

    @AfterEach
    fun tearDown() {
        server.close()
    }

    @Test
    fun `should authenticate and decode foreground state changes`() = runTest {
        server.enqueueJson(server.sessionJson())
        server.enqueue(
            MockResponse
                .Builder()
                .addHeader("Content-Type", "text/event-stream")
                .body(
                    "event: state\n" +
                        "data: {\"@type\":\"StateChange\",\"changed\":" +
                        "{\"acc-1\":{\"Email\":\"email-2\",\"Mailbox\":\"mailbox-3\"}}}\n\n",
                ).build(),
        )
        client.connect(
            server.url("/").toString(),
            dev.kosslan.mail.core.jmap.Credentials.Basic("user", "password"),
        )
        server.takeRequest()

        val change = client.stateChanges().first()

        assertEquals("email-2", change.changed.getValue("acc-1").getValue("Email"))
        val request = server.takeRequest()
        assertEquals(
            "/eventsource/?types=*&closeafter=no&ping=30",
            request.url.encodedPath + "?" + request.url.encodedQuery,
        )
        assertEquals(Credentials.basic("user", "password"), request.headers["Authorization"])
    }
}
