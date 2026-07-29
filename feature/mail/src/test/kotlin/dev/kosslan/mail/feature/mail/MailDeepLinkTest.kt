package dev.kosslan.mail.feature.mail

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MailDeepLinkTest {
    @Test
    fun `notification target becomes the selected thread summary`() {
        val receivedAt = Instant.parse("2026-07-23T12:00:00Z")

        val summary =
            MailDeepLink(
                emailId = "email-1",
                threadId = "thread-1",
                subject = "Hello",
            ).toEmailSummary("account-1", receivedAt)

        assertEquals("email-1", summary.id)
        assertEquals("thread-1", summary.threadId)
        assertEquals("Hello", summary.subject)
        assertEquals(receivedAt, summary.receivedAt)
        assertNull(summary.sender)
    }
}
