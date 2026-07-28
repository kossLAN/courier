package dev.kosslan.mail.core.model

import java.time.Instant

/** User intent that produced a compose draft. */
public enum class ComposeMode {
    /** A new message with no source email. */
    NEW,

    /** A reply addressed to the original sender. */
    REPLY,

    /** A reply addressed to the sender and original recipients. */
    REPLY_ALL,

    /** A forwarded copy of the source message. */
    FORWARD,

    /** Continued editing of a saved draft email, carried over verbatim. */
    DRAFT,
}

/** Editable representation of a compose body. */
public enum class ComposeBodyFormat {
    /** HTML edited through the isolated rich-text editor. */
    RICH_TEXT,

    /** Plain text edited through a native text field. */
    PLAIN_TEXT,
}

/**
 * Attachment retained with a local draft.
 *
 * [contentUri] identifies a locally selected document before upload, while
 * [blobId] identifies the uploaded JMAP blob. A recovered draft may contain
 * either or both during a send retry.
 */
public data class DraftAttachment(
    public val id: String,
    public val contentUri: String?,
    public val blobId: String?,
    public val type: String,
    public val name: String,
    public val size: Long?,
    public val disposition: String = "attachment",
    public val contentId: String? = null,
)

/** Complete local compose snapshot that survives process death. */
public data class MailDraft(
    public val id: String,
    public val mode: ComposeMode = ComposeMode.NEW,
    public val bodyFormat: ComposeBodyFormat = ComposeBodyFormat.RICH_TEXT,
    public val identityId: String? = null,
    public val from: EmailAddress? = null,
    public val to: List<EmailAddress> = emptyList(),
    public val cc: List<EmailAddress> = emptyList(),
    public val bcc: List<EmailAddress> = emptyList(),
    public val subject: String = "",
    public val htmlBody: String? = null,
    public val textBody: String = "",
    public val attachments: List<DraftAttachment> = emptyList(),
    public val inReplyTo: String? = null,
    public val references: String? = null,
    /** Id of the server draft email this draft continues; destroyed after send. */
    public val sourceEmailId: String? = null,
    public val createdAt: Instant,
    public val updatedAt: Instant,
    public val pendingSendAt: Instant? = null,
)

/** Cached RFC 8621 submission identity exposed to compose UI. */
public data class MailIdentity(
    public val id: String,
    public val name: String,
    public val email: String,
    public val replyTo: List<EmailAddress> = emptyList(),
    public val bcc: List<EmailAddress> = emptyList(),
    public val textSignature: String? = null,
    public val htmlSignature: String? = null,
    public val mayDelete: Boolean = false,
)

/** Reusable local compose template compatible with the RN export shape. */
public data class EmailTemplate(
    public val id: String,
    public val name: String,
    public val subject: String,
    public val body: String,
    public val category: String = "",
    public val isFavorite: Boolean = false,
    public val createdAt: Instant,
    public val updatedAt: Instant,
)

/** Result identifiers returned after handing an outgoing draft to JMAP. */
public data class SendReceipt(
    public val scheduled: Boolean,
    public val sendAt: Instant?,
    public val emailId: String?,
    public val submissionId: String?,
)

/** Display-ready future server-side submission. */
public data class ScheduledMessage(
    public val submissionId: String,
    public val emailId: String,
    public val identityId: String,
    public val threadId: String?,
    public val sendAt: Instant,
    public val subject: String?,
    public val to: List<EmailAddress>,
    public val from: List<EmailAddress>,
    public val preview: String?,
)
