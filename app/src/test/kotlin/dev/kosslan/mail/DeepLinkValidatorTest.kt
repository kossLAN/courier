package dev.kosslan.mail

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class DeepLinkValidatorTest {
    @Test
    fun `accepts notification extras for a known account`() {
        val target =
            notificationTarget(
                accountId = ACCOUNT_ID,
                emailId = "email-1",
                threadId = "thread-1",
            )

        val result = DeepLinkValidator.validate(target, setOf(ACCOUNT_ID))

        assertEquals(
            NotificationTarget(ACCOUNT_ID, "email-1", "thread-1", "Subject"),
            result,
        )
    }

    @Test
    fun `rejects forged extras for an unknown account`() {
        val target = notificationTarget("attacker@example.com", "email-1", "thread-1")

        assertNull(DeepLinkValidator.validate(target, setOf(ACCOUNT_ID)))
    }

    @Test
    fun `rejects malformed opaque ids`() {
        val target = notificationTarget(ACCOUNT_ID, "email\n1", "thread-1")

        assertNull(DeepLinkValidator.validate(target, setOf(ACCOUNT_ID)))
    }

    @Test
    fun `accepts only exact authentication callback intents`() {
        val valid =
            "couriermobile://auth/callback#state=single-use&flow=password"
        val attacks =
            listOf(
                "https://attacker.example/callback#state=single-use",
                "couriermobile://attacker@auth/callback#state=single-use",
                "couriermobile://auth:443/callback#state=single-use",
                "couriermobile://auth/callback?state=single-use",
            )

        assertEquals(valid, DeepLinkValidator.validateAuthCallback(valid))
        attacks.forEach { attack ->
            assertNull(DeepLinkValidator.validateAuthCallback(attack), attack)
        }
    }

    private fun notificationTarget(
        accountId: String,
        emailId: String,
        threadId: String,
    ): NotificationTarget = NotificationTarget(
        accountId = accountId,
        emailId = emailId,
        threadId = threadId,
        subject = "Subject",
    )
}

private const val ACCOUNT_ID = "person@example.com@mail.example.com"
