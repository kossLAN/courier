package dev.kosslan.mail.core.data.auth

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.common.Clock
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WebmailHandoffProtocolTest {
    private val protocol =
        WebmailHandoffProtocol(
            clock = Clock { NOW_EPOCH_MILLIS },
        )

    @Test
    fun `builds the webmail login URL with redirect and state`() {
        val url = protocol.buildLoginUrl("https://mail.example.com/", "single-use-state")

        assertEquals(
            "https://mail.example.com/login" +
                "?mobile_redirect_uri=couriermobile%3A%2F%2Fauth%2Fcallback" +
                "&mobile_state=single-use-state",
            url,
        )
    }

    @Test
    fun `accepts the callback scheme required by current Courier webmail`() {
        val result =
            protocol.parseCallback(
                "couriermobile://auth/callback" +
                    "#state=expected&flow=password&server_url=https%3A%2F%2Fmail.example.com" +
                    "&username=person%40example.com&password=s3cret",
                expectedState = "expected",
            )

        assertInstanceOf(WebmailHandoffResult.Password::class.java, assertSuccess(result))
    }

    @Test
    fun `rejects a callback whose state does not match`() {
        val result =
            protocol.parseCallback(
                "dev.kosslan.mail://oauth#state=other&flow=password",
                expectedState = "expected",
            )

        assertInstanceOf(AppResult.Failure::class.java, result)
    }

    @Test
    fun `rejects callbacks with spoofed authority components`() {
        val credentials =
            "#state=expected&flow=password&server_url=https%3A%2F%2Fmail.example.com" +
                "&username=person%40example.com&password=s3cret"
        val callbacks =
            listOf(
                "couriermobile://attacker@auth/callback$credentials",
                "couriermobile://auth:443/callback$credentials",
                "couriermobile://auth/callback?state=expected$credentials",
                "dev.kosslan.mail://attacker@oauth$credentials",
            )

        callbacks.forEach { callback ->
            assertInstanceOf(
                AppResult.Failure::class.java,
                protocol.parseCallback(callback, expectedState = "expected"),
                callback,
            )
        }
    }

    @Test
    fun `malformed callback encoding returns protocol failure`() {
        val result =
            protocol.parseCallback(
                "dev.kosslan.mail://oauth#state=%&flow=password",
                expectedState = "expected",
            )

        assertInstanceOf(AppResult.Failure::class.java, result)
    }

    @Test
    fun `parses password handoff credentials from the URL fragment`() {
        val result =
            protocol.parseCallback(
                "dev.kosslan.mail://oauth" +
                    "#state=expected&flow=password&server_url=https%3A%2F%2Fmail.example.com" +
                    "&username=person%40example.com&password=s3cret",
                expectedState = "expected",
            )

        val handoff = assertSuccess(result)
        val password = assertInstanceOf(WebmailHandoffResult.Password::class.java, handoff)
        assertEquals("https://mail.example.com", password.serverUrl)
        assertEquals("person@example.com", password.username)
        assertEquals("s3cret", password.password)
    }

    @Test
    fun `parses complete OAuth handoff tokens and computes expiry`() {
        val result =
            protocol.parseCallback(
                "dev.kosslan.mail://oauth" +
                    "#state=expected&flow=oauth&server_url=https%3A%2F%2Fmail.example.com" +
                    "&access_token=access&refresh_token=refresh&expires_in=3600" +
                    "&token_endpoint=https%3A%2F%2Fauth.example.com%2Ftoken" +
                    "&client_id=android-mail",
                expectedState = "expected",
            )

        val oauth = assertInstanceOf(WebmailHandoffResult.OAuth::class.java, assertSuccess(result))
        assertEquals("access", oauth.tokens.accessToken)
        assertEquals("refresh", oauth.tokens.refreshToken)
        assertEquals(NOW_EPOCH_MILLIS + 3_600_000L, oauth.tokens.expiresAtEpochMillis)
    }

    private fun assertSuccess(result: AppResult<WebmailHandoffResult>): WebmailHandoffResult {
        assertTrue(result is AppResult.Success)
        return (result as AppResult.Success).value
    }

    private companion object {
        const val NOW_EPOCH_MILLIS: Long = 1_700_000_000_000L
    }
}
