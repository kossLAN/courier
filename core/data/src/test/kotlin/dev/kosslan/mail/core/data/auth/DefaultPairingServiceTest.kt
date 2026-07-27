package dev.kosslan.mail.core.data.auth

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.common.Clock
import dev.kosslan.mail.core.jmap.ClientCertificateSource
import java.security.PrivateKey
import java.security.cert.X509Certificate
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class DefaultPairingServiceTest {
    private lateinit var server: MockWebServer
    private lateinit var service: PairingService

    @BeforeEach
    fun setUp() {
        server = MockWebServer()
        server.start()
        service =
            DefaultPairingService(
                baseHttpClient = OkHttpClient(),
                certificateSource = EmptyCertificateSource,
                clock = Clock { NOW_EPOCH_MILLIS },
            )
    }

    @AfterEach
    fun tearDown() {
        server.close()
    }

    @Test
    fun `redeems a one-time pairing code for an OAuth bundle`() = runTest {
        server.enqueue(
            MockResponse
                .Builder()
                .addHeader("Content-Type", "application/json")
                .body(
                    """
                    {
                      "server_url": "https://mail.example.com",
                      "access_token": "access",
                      "refresh_token": "refresh",
                      "expires_in": 3600,
                      "token_endpoint": "https://auth.example.com/token",
                      "client_id": "android-mail"
                    }
                    """.trimIndent(),
                ).build(),
        )

        val result = service.redeem(server.url("/").toString(), "one-time-code")

        val pairing = assertInstanceOf(AppResult.Success::class.java, result).value as PairingResult
        assertEquals("https://mail.example.com", pairing.serverUrl)
        assertEquals("access", pairing.tokens.accessToken)
        assertEquals(NOW_EPOCH_MILLIS + 3_600_000L, pairing.tokens.expiresAtEpochMillis)
        assertEquals(
            """{"pairing_code":"one-time-code"}""",
            server.takeRequest().body?.utf8(),
        )
    }

    @Test
    fun `maps an expired pairing code to authentication failure`() = runTest {
        server.enqueue(MockResponse(code = 400))

        val result = service.redeem(server.url("/").toString(), "expired")

        val failure = assertInstanceOf(AppResult.Failure::class.java, result)
        assertInstanceOf(AppError.Authentication::class.java, failure.error)
    }

    @Test
    fun `rejects a successful response missing token material`() = runTest {
        server.enqueue(
            MockResponse
                .Builder()
                .addHeader("Content-Type", "application/json")
                .body("""{"server_url":"https://mail.example.com"}""")
                .build(),
        )

        val result = service.redeem(server.url("/").toString(), "code")

        val failure = assertInstanceOf(AppResult.Failure::class.java, result)
        assertInstanceOf(AppError.Protocol::class.java, failure.error)
    }

    private companion object {
        const val NOW_EPOCH_MILLIS: Long = 1_700_000_000_000L
    }
}

private object EmptyCertificateSource : ClientCertificateSource {
    override fun privateKey(alias: String): PrivateKey? = null

    override fun certificateChain(alias: String): Array<X509Certificate>? = null
}
