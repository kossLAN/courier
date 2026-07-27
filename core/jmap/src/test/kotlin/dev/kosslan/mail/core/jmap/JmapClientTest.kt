package dev.kosslan.mail.core.jmap

import java.util.Base64
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.Headers.Companion.headersOf
import okhttp3.OkHttpClient
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class JmapClientTest {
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
    fun `should authenticate and establish session`() = runTest {
        server.enqueueJson(server.sessionJson())

        val session =
            client.connect(
                server.url("/").toString(),
                Credentials.Basic("user", "pass"),
            )

        assertEquals("state-1", session.state)
        assertTrue(client.isConnected)
        assertEquals("acc-1", client.accountId)
    }

    @Test
    fun `should throw AuthenticationException on 401`() {
        server.enqueue(MockResponse(code = 401))

        assertThrows(AuthenticationException::class.java) {
            runTest {
                client.connect(
                    server.url("/").toString(),
                    Credentials.Basic("user", "bad"),
                )
            }
        }
    }

    @Test
    fun `should throw on non-ok session response`() {
        server.enqueue(MockResponse(code = 500))

        val error =
            assertThrows(NetworkException::class.java) {
                runTest {
                    client.connect(
                        server.url("/").toString(),
                        Credentials.Basic("user", "pass"),
                    )
                }
            }

        assertTrue(error.message.orEmpty().contains("Session discovery failed: 500"))
    }

    @Test
    fun `should strip trailing slashes from server URL`() = runTest {
        server.enqueueJson(server.sessionJson())

        client.connect(
            server.url("/").toString() + "///",
            Credentials.Basic("user", "pass"),
        )

        assertEquals("/.well-known/jmap", server.takeRequest().target)
    }

    @Test
    fun `should map an unsupported server URL scheme to a protocol error`() {
        assertThrows(ProtocolException::class.java) {
            runTest {
                client.connect(
                    "ftp://mail.example.com",
                    Credentials.Basic("user", "pass"),
                )
            }
        }
    }

    @Test
    fun `should use Basic auth header`() = runTest {
        server.enqueueJson(server.sessionJson())

        client.connect(
            server.url("/").toString(),
            Credentials.Basic("user", "pass"),
        )

        val encoded = Base64.getEncoder().encodeToString("user:pass".toByteArray())
        assertEquals("Basic $encoded", server.takeRequest().headers["Authorization"])
    }

    @Test
    fun `should use Bearer auth`() = runTest {
        server.enqueueJson(server.sessionJson())

        client.connect(
            server.url("/").toString(),
            Credentials.Bearer("my-token"),
        )

        assertEquals("Bearer my-token", server.takeRequest().headers["Authorization"])
        assertTrue(client.isConnected)
    }

    @Test
    fun `should make JMAP API request`() = runTest {
        connect()
        server.enqueueJson(
            """
                {
                  "methodResponses": [
                    ["Mailbox/get", {"list": []}, "0"]
                  ]
                }
            """.trimIndent(),
        )

        val result =
            client.request {
                call(MailboxGet, MailboxGetArgs("acc-1"))
            }

        assertEquals(emptyList<String>(), result.list)
        assertEquals("/jmap/", server.takeRequest().target)
    }

    @Test
    fun `should throw AuthenticationException on 401 during request`() = runTest {
        connect()
        server.enqueue(MockResponse(code = 401))

        expectThrows<AuthenticationException> {
            client.request<MailboxGetResponse> {
                call(MailboxGet, MailboxGetArgs("acc-1"))
            }
        }
    }

    @Test
    fun `should throw RateLimitException on 429`() = runTest {
        connect()
        server.enqueue(
            MockResponse(
                code = 429,
                headers = headersOf("Retry-After", "10"),
            ),
        )

        val error =
            expectThrows<RateLimitException> {
                client.request<MailboxGetResponse> {
                    call(MailboxGet, MailboxGetArgs("acc-1"))
                }
            }

        assertEquals(10_000L, error.retryAfterMillis)
    }

    @Test
    fun `should throw if not connected`() = runTest {
        expectThrows<IllegalStateException> {
            client.request<MailboxGetResponse> {
                call(MailboxGet, MailboxGetArgs("acc-1"))
            }
        }
    }

    @Test
    fun `should send correct request body`() = runTest {
        connect()
        server.enqueueJson(
            """
                {
                  "methodResponses": [
                    ["Mailbox/get", {"list": []}, "0"]
                  ]
                }
            """.trimIndent(),
        )

        client.request {
            call(MailboxGet, MailboxGetArgs("acc-1"))
        }

        val body = server.takeRequest().body?.utf8().orEmpty()
        assertTrue(
            body.contains(
                "\"using\":[\"urn:ietf:params:jmap:core\",\"urn:ietf:params:jmap:mail\"]",
            ),
        )
        assertTrue(body.contains("[\"Mailbox/get\",{\"accountId\":\"acc-1\"},\"0\"]"))
    }

    @Test
    fun `should detect capabilities from session`() = runTest {
        connect()

        assertTrue(client.hasCapability(JmapCapabilities.MAIL))
        assertFalse(client.hasCapability(JmapCapabilities.CALENDARS))
    }

    @Test
    fun `should fall back to core account`() = runTest {
        server.enqueueJson(
            server.sessionJson(
                primaryAccounts = """"urn:ietf:params:jmap:core": "core-acc"""",
                accounts =
                    """
                        "core-acc": {
                          "name": "test",
                          "isPersonal": true,
                          "isReadOnly": false
                        }
                    """.trimIndent(),
            ),
        )

        client.connect(server.url("/").toString(), Credentials.Bearer("token"))

        assertEquals("core-acc", client.accountId)
    }

    @Test
    fun `should fall back to first account`() = runTest {
        server.enqueueJson(
            server.sessionJson(
                primaryAccounts = "",
                accounts =
                    """
                        "only-acc": {
                          "name": "test",
                          "isPersonal": true,
                          "isReadOnly": false
                        }
                    """.trimIndent(),
            ),
        )

        client.connect(server.url("/").toString(), Credentials.Bearer("token"))

        assertEquals("only-acc", client.accountId)
    }

    @Test
    fun `should throw if no accounts at all`() {
        server.enqueueJson(server.sessionJson(primaryAccounts = "", accounts = ""))

        assertThrows(ProtocolException::class.java) {
            runTest {
                client.connect(server.url("/").toString(), Credentials.Bearer("token"))
            }
        }
    }

    private suspend fun connect() {
        server.enqueueJson(server.sessionJson())
        client.connect(
            server.url("/").toString(),
            Credentials.Basic("user", "pass"),
        )
        server.takeRequest()
    }

    private suspend inline fun <reified Error : Throwable> expectThrows(
        crossinline block: suspend () -> Unit,
    ): Error {
        try {
            block()
        } catch (error: Throwable) {
            assertTrue(error is Error, "Expected ${Error::class.simpleName}, got $error")
            return error as Error
        }
        throw AssertionError("Expected ${Error::class.simpleName} to be thrown")
    }

    @Serializable
    private data class MailboxGetArgs(val accountId: String)

    @Serializable
    private data class MailboxGetResponse(val list: List<String>)

    private data object MailboxGet : JmapMethod<MailboxGetArgs, MailboxGetResponse> {
        override val name: String = "Mailbox/get"
        override val capability: String = JmapCapabilities.MAIL
        override val argumentsSerializer = MailboxGetArgs.serializer()
        override val responseSerializer = MailboxGetResponse.serializer()
    }
}
