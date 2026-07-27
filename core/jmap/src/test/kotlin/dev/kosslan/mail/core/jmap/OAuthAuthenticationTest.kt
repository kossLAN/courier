package dev.kosslan.mail.core.jmap

import dev.kosslan.mail.core.common.Clock
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class OAuthAuthenticationTest {
    private lateinit var server: MockWebServer
    private val persistedTokens = mutableListOf<OAuthTokens>()

    @BeforeEach
    fun setUp() {
        server = MockWebServer()
        server.start()
        persistedTokens.clear()
    }

    @AfterEach
    fun tearDown() {
        server.close()
    }

    @Test
    fun `proactively refreshes within the sixty second expiry leeway`() = runTest {
        enqueueRefresh("fresh-access")
        server.enqueueJson(server.sessionJson())

        client().connect(
            server.url("/").toString(),
            Credentials.Bearer(tokens(expiresAtEpochMillis = NOW_EPOCH_MILLIS + 60_000L)),
        )

        val refreshRequest = server.takeRequest()
        assertEquals("/token", refreshRequest.target)
        assertEquals(
            "grant_type=refresh_token&refresh_token=refresh-token&client_id=client-id",
            refreshRequest.body?.utf8(),
        )
        assertEquals(
            "Bearer fresh-access",
            server.takeRequest().headers["Authorization"],
        )
        assertEquals(listOf("fresh-access"), persistedTokens.map(OAuthTokens::accessToken))
    }

    @Test
    fun `does not proactively refresh outside the expiry leeway`() = runTest {
        server.enqueueJson(server.sessionJson())

        client().connect(
            server.url("/").toString(),
            Credentials.Bearer(tokens(expiresAtEpochMillis = NOW_EPOCH_MILLIS + 60_001L)),
        )

        assertEquals(1, server.requestCount)
        assertEquals(
            "Bearer old-access",
            server.takeRequest().headers["Authorization"],
        )
        assertEquals(emptyList<OAuthTokens>(), persistedTokens)
    }

    @Test
    fun `reactively refreshes and retries once after a 401`() = runTest {
        server.enqueueJson(server.sessionJson())
        server.enqueue(MockResponse(code = 401))
        enqueueRefresh("reactive-access")
        server.enqueueJson(mailboxGetResponse())
        val client = client()
        client.connect(server.url("/").toString(), Credentials.Bearer(tokens()))
        server.takeRequest()

        client.request {
            call(MailboxGet, MailboxGetArgs("acc-1"))
        }

        val failedRequest = server.takeRequest()
        val refreshRequest = server.takeRequest()
        val retriedRequest = server.takeRequest()
        assertEquals("Bearer old-access", failedRequest.headers["Authorization"])
        assertEquals("/token", refreshRequest.target)
        assertEquals("Bearer reactive-access", retriedRequest.headers["Authorization"])
        assertEquals(listOf("reactive-access"), persistedTokens.map(OAuthTokens::accessToken))
    }

    @Test
    fun `does not retry a second 401`() {
        server.enqueueJson(server.sessionJson())
        server.enqueue(MockResponse(code = 401))
        enqueueRefresh("rejected-access")
        server.enqueue(MockResponse(code = 401))
        val client = client()

        assertThrows(AuthenticationException::class.java) {
            runTest {
                client.connect(server.url("/").toString(), Credentials.Bearer(tokens()))
                client.request<MailboxGetResponse> {
                    call(MailboxGet, MailboxGetArgs("acc-1"))
                }
            }
        }

        assertEquals(4, server.requestCount)
    }

    private fun client(): JmapClient = JmapClient(
        httpClient = OkHttpClient(),
        clock = Clock { NOW_EPOCH_MILLIS },
        onOAuthTokensChanged = { persistedTokens += it },
    )

    private fun tokens(expiresAtEpochMillis: Long = NOW_EPOCH_MILLIS + 3_600_000L): OAuthTokens =
        OAuthTokens(
            accessToken = "old-access",
            refreshToken = "refresh-token",
            expiresAtEpochMillis = expiresAtEpochMillis,
            tokenEndpoint = server.url("/token").toString(),
            clientId = "client-id",
        )

    private fun enqueueRefresh(accessToken: String) {
        server.enqueueJson(
            """
            {
              "access_token": "$accessToken",
              "refresh_token": "rotated-refresh-token",
              "expires_in": 3600
            }
            """.trimIndent(),
        )
    }

    private fun mailboxGetResponse(): String =
        """
        {
          "methodResponses": [
            ["Mailbox/get", {"list": []}, "0"]
          ]
        }
        """.trimIndent()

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

    private companion object {
        const val NOW_EPOCH_MILLIS: Long = 1_700_000_000_000L
    }
}
