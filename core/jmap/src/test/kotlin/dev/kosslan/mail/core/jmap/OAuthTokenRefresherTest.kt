package dev.kosslan.mail.core.jmap

import dev.kosslan.mail.core.common.Clock
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

class OAuthTokenRefresherTest {
    private lateinit var server: MockWebServer
    private lateinit var refresher: OAuthTokenRefresher

    @BeforeEach
    fun setUp() {
        server = MockWebServer()
        server.start()
        refresher =
            OAuthTokenRefresher(
                httpClient = OkHttpClient(),
                clock = Clock { NOW_EPOCH_MILLIS },
            )
    }

    @AfterEach
    fun tearDown() {
        server.close()
    }

    @Test
    @DisplayName(
        "should only send a single HTTP request when refreshOAuthAccessToken is called " +
            "concurrently with the same refresh token",
    )
    fun concurrentRefreshIsSingleFlight() = runTest {
        val tokens = tokens("same-refresh-token")
        server.enqueue(
            MockResponse
                .Builder()
                .body(
                    """
                        {
                          "access_token": "new-access-token",
                          "refresh_token": "rotated-refresh-token",
                          "expires_in": 3600
                        }
                    """.trimIndent(),
                ).bodyDelay(50, TimeUnit.MILLISECONDS)
                .build(),
        )

        val first = async { refresher.refresh(tokens) }
        val second = async { refresher.refresh(tokens) }
        val (firstResult, secondResult) = awaitAll(first, second)

        assertEquals(1, server.requestCount)
        assertEquals("new-access-token", firstResult.accessToken)
        assertEquals("rotated-refresh-token", firstResult.refreshToken)
        assertEquals(firstResult, secondResult)
        assertEquals(NOW_EPOCH_MILLIS + 3_600_000L, firstResult.expiresAtEpochMillis)

        server.enqueueJson("""{"access_token":"another-access-token"}""")
        val thirdResult = refresher.refresh(tokens)

        assertEquals(2, server.requestCount)
        assertEquals("another-access-token", thirdResult.accessToken)
    }

    @Test
    fun `should propagate errors to all waiters if the HTTP request fails`() = runTest {
        val tokens = tokens("failing-refresh-token")
        server.enqueue(
            MockResponse
                .Builder()
                .code(400)
                .bodyDelay(50, TimeUnit.MILLISECONDS)
                .build(),
        )

        val first = async { runCatching { refresher.refresh(tokens) }.exceptionOrNull() }
        val second = async { runCatching { refresher.refresh(tokens) }.exceptionOrNull() }
        val errors = awaitAll(first, second)

        assertEquals(1, server.requestCount)
        errors.forEach { error ->
            assertInstanceOf(AuthenticationException::class.java, error)
            assertEquals("Token refresh failed: 400", error?.message)
        }
    }

    private fun tokens(refreshToken: String): OAuthTokens = OAuthTokens(
        accessToken = "old-access",
        refreshToken = refreshToken,
        expiresAtEpochMillis = 123_456L,
        tokenEndpoint = server.url("/token").toString(),
        clientId = "client-id-123",
    )

    private companion object {
        const val NOW_EPOCH_MILLIS: Long = 1_700_000_000_000L
    }
}
