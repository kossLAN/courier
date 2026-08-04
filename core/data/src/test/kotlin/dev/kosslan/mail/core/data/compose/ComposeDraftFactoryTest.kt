package dev.kosslan.mail.core.data.compose

import dev.kosslan.mail.core.model.ComposeMode
import dev.kosslan.mail.core.model.EmailAddress
import dev.kosslan.mail.core.model.EmailAttachment
import dev.kosslan.mail.core.model.EmailBody
import dev.kosslan.mail.core.model.EmailKey
import dev.kosslan.mail.core.model.EmailSummary
import dev.kosslan.mail.core.model.MailIdentity
import dev.kosslan.mail.core.model.ThreadKey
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
    fun `reply targets the sender of a received message`() {
        val draft =
            ComposeDraftFactory.create(
                id = "draft-1",
                mode = ComposeMode.REPLY,
                source = source(),
                identity = identity(),
                now = NOW,
            )

        assertEquals(listOf("sender@example.com"), draft.to.map(EmailAddress::email))
    }

    @Test
    fun `reply to a message the identity sent targets its original recipients`() {
        val sent =
            source().copy(
                from = listOf(EmailAddress("Alice", "Alice@Example.com")),
                to =
                    listOf(
                        EmailAddress("Bob", "bob@example.com"),
                        EmailAddress("Carol", "carol@example.com"),
                    ),
            )

        val draft =
            ComposeDraftFactory.create(
                id = "draft-1",
                mode = ComposeMode.REPLY,
                source = sent,
                identity = identity(),
                now = NOW,
            )

        assertEquals(
            listOf("bob@example.com", "carol@example.com"),
            draft.to.map(EmailAddress::email),
        )
    }

    @Test
    fun `reply to own mail still honors an explicit reply-to`() {
        val sent =
            source().copy(
                from = listOf(EmailAddress("Alice", "alice@example.com")),
                to = listOf(EmailAddress("Bob", "bob@example.com")),
                replyTo = listOf(EmailAddress("List", "list@example.com")),
            )

        val draft =
            ComposeDraftFactory.create(
                id = "draft-1",
                mode = ComposeMode.REPLY,
                source = sent,
                identity = identity(),
                now = NOW,
            )

        assertEquals(listOf("list@example.com"), draft.to.map(EmailAddress::email))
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

    @Test
    fun `draft mode carries the saved draft over verbatim`() {
        val draft =
            ComposeDraftFactory.create(
                id = "draft-1",
                mode = ComposeMode.DRAFT,
                source = source(),
                identity = identity(),
                now = NOW,
            )

        assertEquals("Project", draft.subject)
        assertEquals(
            listOf("alice@example.com", "other@example.com"),
            draft.to.map(EmailAddress::email),
        )
        assertEquals(
            listOf("alice@example.com", "copy@example.com"),
            draft.cc.map(EmailAddress::email),
        )
        assertEquals("<p>Original</p>", draft.htmlBody)
        assertEquals("sender@example.com", draft.from?.email)
        assertEquals("blob-1", draft.attachments.single().blobId)
        assertEquals("<message-0@example.com>", draft.references)
        assertEquals(null, draft.inReplyTo)
        assertEquals("email-1", draft.sourceEmailId)
    }

    @Test
    fun `draft mode falls back to safe html for plain text drafts`() {
        val draft =
            ComposeDraftFactory.create(
                id = "draft-1",
                mode = ComposeMode.DRAFT,
                source = source().copy(sanitizedHtml = null, plainText = "Line <one>"),
                identity = identity(),
                now = NOW,
            )

        assertTrue(draft.htmlBody.orEmpty().contains("Line &lt;one&gt;"))
        assertEquals("Line <one>", draft.textBody)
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
            key = EmailKey(ACCOUNT, "email-1"),
            threadKey = ThreadKey(ACCOUNT, "thread-1"),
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
                localAccountId = ACCOUNT,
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

private const val ACCOUNT = "person@example.com@mail.example.com"
