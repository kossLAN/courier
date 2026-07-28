package dev.kosslan.mail.core.database

/** Compose intent retained with a local draft. */
public enum class StoredComposeMode {
    /** A new message with no source email. */
    NEW,

    /** A reply addressed to the original sender. */
    REPLY,

    /** A reply addressed to the sender and original recipients. */
    REPLY_ALL,

    /** A forwarded copy of the source message. */
    FORWARD,

    /** Continued editing of a saved draft email. */
    DRAFT,
}

/** Editable body representation retained with a local draft. */
public enum class StoredBodyFormat {
    /** HTML edited by the isolated rich-text WebView. */
    RICH_TEXT,

    /** Plain text edited by a Compose text field. */
    PLAIN_TEXT,
}

/** Persistence representation of an outgoing email address. */
public data class StoredAddress(public val name: String?, public val email: String)

/** Attachment selected for a draft, before or after JMAP blob upload. */
public data class StoredDraftAttachment(
    public val id: String,
    public val contentUri: String?,
    public val blobId: String?,
    public val type: String,
    public val name: String,
    public val size: Long?,
    public val disposition: String,
    public val contentId: String?,
)

/** Complete process-death-safe compose snapshot. */
public data class StoredDraft(
    public val id: String,
    public val composeMode: StoredComposeMode,
    public val bodyFormat: StoredBodyFormat,
    public val identityId: String?,
    public val from: StoredAddress?,
    public val to: List<StoredAddress>,
    public val cc: List<StoredAddress>,
    public val bcc: List<StoredAddress>,
    public val subject: String,
    public val htmlBody: String?,
    public val textBody: String,
    public val attachments: List<StoredDraftAttachment>,
    public val inReplyTo: String?,
    public val references: String?,
    public val sourceEmailId: String? = null,
    public val createdAtEpochMillis: Long,
    public val updatedAtEpochMillis: Long,
    public val pendingSendAtEpochMillis: Long?,
)

/** Cached RFC 8621 submission identity without exposing a wire DTO. */
public data class StoredIdentity(
    public val id: String,
    public val name: String,
    public val email: String,
    public val replyTo: List<StoredAddress>,
    public val bcc: List<StoredAddress>,
    public val textSignature: String?,
    public val htmlSignature: String?,
    public val mayDelete: Boolean,
)

/** Local reusable compose template compatible with the RN export shape. */
public data class StoredEmailTemplate(
    public val id: String,
    public val name: String,
    public val subject: String,
    public val body: String,
    public val category: String,
    public val isFavorite: Boolean,
    public val createdAtEpochMillis: Long,
    public val updatedAtEpochMillis: Long,
)
