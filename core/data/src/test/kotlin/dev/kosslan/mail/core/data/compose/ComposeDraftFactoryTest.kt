package dev.kosslan.mail.core.data.compose

import dev.kosslan.mail.core.model.ComposeMode
import dev.kosslan.mail.core.model.EmailAddress
import dev.kosslan.mail.core.model.EmailAttachment
import dev.kosslan.mail.core.model.EmailBody
import dev.kosslan.mail.core.model.EmailSummary
import dev.kosslan.mail.core.model.MailIdentity
import java.time.Instant
import java.util.Locale
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ComposeDraftFactoryTest {
    @Test
    fun `reply all excludes the active identity and preserves reply headers`() {
        val draft =
            ComposeDraftFactory.create(
                id = "draft-1",
                mode = ComposeMode.REPLY_ALL,
                source = source(),
                identity = identity(),
                now = NOW,
                options =
                    ComposeDraftOptions(
                        locale = Locale.US,
                        unknownSenderLabel = "Unknown",
                    ),
            )

        assertEquals(
            listOf("sender@example.com", "other@example.com"),
            draft.to.map(EmailAddress::email),
        )
        assertEquals(listOf("copy@example.com"), draft.cc.map(EmailAddress::email))
        assertEquals("Re: Project", draft.subject)
        assertEquals("<message-1@example.com>", draft.inReplyTo)
        assertEquals(
            "<message-0@example.com> <message-1@example.com>",
            draft.references,
        )
        assertTrue(draft.htmlBody.orEmpty().contains("<blockquote"))
        assertTrue(draft.htmlBody.orEmpty().contains("<strong>Alice</strong>"))
    }

    @Test
    fun `forward carries server blobs as sendable attachments`() {
        val draft =
            ComposeDraftFactory.create(
                id = "draft-1",
                mode = ComposeMode.FORWARD,
                source = source(),
                identity = identity(),
                now = NOW,
            )

        assertEquals("Fwd: Project", draft.subject)
        assertEquals("blob-1", draft.attachments.single().blobId)
        assertTrue(draft.htmlBody.orEmpty().contains("Forwarded message"))
    }
}

private fun identity(): MailIdentity = MailIdentity(
    id = "identity-1",
    name = "Alice",
    email = "alice@example.com",
    htmlSignature = "<strong>Alice</strong>",
)

private fun source(): EmailBody = EmailBody(
    summary =
        EmailSummary(
            id = "email-1",
            threadId = "thread-1",
            mailboxIds = setOf("inbox"),
            keywords = emptySet(),
            size = 100,
            receivedAt = NOW,
            sender = EmailAddress("Sender", "sender@example.com"),
            recipients = emptyList(),
            subject = "Project",
            preview = "Preview",
            hasAttachment = true,
        ),
    sentAt = NOW,
    from = listOf(EmailAddress("Sender", "sender@example.com")),
    to =
        listOf(
            EmailAddress("Alice", "alice@example.com"),
            EmailAddress("Other", "other@example.com"),
        ),
    cc =
        listOf(
            EmailAddress("Alice", "alice@example.com"),
            EmailAddress("Copy", "copy@example.com"),
        ),
    bcc = emptyList(),
    replyTo = emptyList(),
    sanitizedHtml = "<p>Original</p>",
    plainText = "Original",
    attachments =
        listOf(
            EmailAttachment(
                blobId = "blob-1",
                type = "application/pdf",
                name = "report.pdf",
                size = 100,
                disposition = "attachment",
                contentId = null,
            ),
        ),
    rawBlobId = "raw-1",
    messageId = "<message-1@example.com>",
    references = "<message-0@example.com>",
)

private val NOW = Instant.parse("2026-01-02T12:00:00Z")
