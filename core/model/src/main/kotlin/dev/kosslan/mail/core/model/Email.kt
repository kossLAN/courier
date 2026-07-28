package dev.kosslan.mail.core.model

import java.time.Instant

/** Display-ready RFC 8621 email address. */
public data class EmailAddress(public val name: String?, public val email: String)

/** Cached list-row representation of an email. */
public data class EmailSummary(
    public val id: String,
    public val threadId: String,
    public val mailboxIds: Set<String>,
    public val keywords: Set<String>,
    public val size: Long,
    public val receivedAt: Instant,
    public val sender: EmailAddress?,
    public val recipients: List<String>,
    public val subject: String?,
    public val preview: String?,
    public val hasAttachment: Boolean,
) {
    /** Whether the RFC 8621 `$seen` keyword is absent. */
    public val isUnread: Boolean
        get() = SEEN_KEYWORD !in keywords

    /** Whether the RFC 8621 `$flagged` keyword is present. */
    public val isFlagged: Boolean
        get() = FLAGGED_KEYWORD in keywords

    /** Whether the RFC 8621 `$draft` keyword is present. */
    public val isDraft: Boolean
        get() = DRAFT_KEYWORD in keywords

    /** Copy with the RFC 8621 `$seen` keyword set or cleared. */
    public fun withSeen(seen: Boolean): EmailSummary = copy(
        keywords = if (seen) keywords + SEEN_KEYWORD else keywords - SEEN_KEYWORD,
    )
}

/** One page of cached email summaries and its server query state. */
public data class EmailPage(
    public val emails: List<EmailSummary>,
    public val queryState: String,
    public val total: Int,
)

/** Downloadable or inline MIME attachment. */
public data class EmailAttachment(
    public val blobId: String,
    public val type: String,
    public val name: String?,
    public val size: Long?,
    public val disposition: String?,
    public val contentId: String?,
)

/** Full renderable email content exposed by the data layer. */
public data class EmailBody(
    public val summary: EmailSummary,
    public val sentAt: Instant?,
    public val from: List<EmailAddress>,
    public val to: List<EmailAddress>,
    public val cc: List<EmailAddress>,
    public val bcc: List<EmailAddress>,
    public val replyTo: List<EmailAddress>,
    public val sanitizedHtml: String?,
    public val plainText: String?,
    public val attachments: List<EmailAttachment>,
    public val rawBlobId: String?,
    public val messageId: String? = null,
    public val references: String? = null,
)

/** Server-defined ordering of emails that belong to one thread. */
public data class EmailThread(public val id: String, public val emailIds: List<String>)

private const val SEEN_KEYWORD: String = "\$seen"
private const val FLAGGED_KEYWORD: String = "\$flagged"
private const val DRAFT_KEYWORD: String = "\$draft"
