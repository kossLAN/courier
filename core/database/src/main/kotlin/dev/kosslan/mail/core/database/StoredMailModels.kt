package dev.kosslan.mail.core.database

/** Persistence representation of a mailbox without exposing Room entities. */
public data class StoredMailbox(
    public val id: String,
    public val name: String,
    public val parentId: String?,
    public val role: String?,
    public val sortOrder: Int,
    public val totalEmails: Int,
    public val unreadEmails: Int,
    public val totalThreads: Int,
    public val unreadThreads: Int,
    public val mayReadItems: Boolean,
    public val mayAddItems: Boolean,
    public val mayRemoveItems: Boolean,
    public val maySetSeen: Boolean,
    public val maySetKeywords: Boolean,
    public val mayCreateChild: Boolean,
    public val mayRename: Boolean,
    public val mayDelete: Boolean,
    public val maySubmit: Boolean,
    public val isSubscribed: Boolean,
)

/** Persistence representation of an email-list item without exposing Room entities. */
public data class StoredEmail(
    public val id: String,
    public val threadId: String,
    public val mailboxIds: Set<String>,
    public val keywords: Set<String>,
    public val size: Long,
    public val receivedAtEpochMillis: Long,
    public val senderName: String?,
    public val senderEmail: String?,
    public val recipients: List<String>,
    public val subject: String?,
    public val preview: String?,
    public val hasAttachment: Boolean,
)

/** Ordered cached query result and the JMAP state that produced it. */
public data class StoredEmailPage(
    public val emails: List<StoredEmail>,
    public val queryState: String,
    public val total: Int,
)

/** Cached query placement captured before an optimistic email mutation. */
public data class StoredEmailQueryMembership(
    public val mailboxId: String,
    public val ordinal: Int,
    public val queryState: String,
    public val total: Int,
)

/** Complete cached state needed to roll back or undo an optimistic email mutation. */
public data class StoredEmailMutationSnapshot(
    public val email: StoredEmail,
    public val body: StoredEmailBody?,
    public val queryMemberships: List<StoredEmailQueryMembership>,
)

/** Sanitized, renderable email content cached independently from list summaries. */
public data class StoredEmailBody(
    public val emailId: String,
    public val payloadJson: String,
    public val sanitizedHtml: String?,
    public val plainText: String?,
    public val cachedAtEpochMillis: Long,
    public val lastAccessedAtEpochMillis: Long,
)

/** LRU metadata for one cached email body. */
public data class StoredEmailBodyCacheEntry(
    public val emailId: String,
    public val sizeBytes: Long,
    public val cachedAtEpochMillis: Long,
    public val lastAccessedAtEpochMillis: Long,
)

/** Ordered email identifiers for a cached thread. */
public data class StoredThread(public val id: String, public val emailIds: List<String>)

/** Durable full-state mail mutation type. */
public enum class StoredOutboxKind {
    /** Replaces the complete keyword set. */
    KEYWORDS,

    /** Replaces the complete mailbox membership set. */
    MAILBOXES,

    /** Permanently destroys the email. */
    DESTROY,
}

/** One durable optimistic mutation waiting for remote convergence. */
public data class StoredOutboxOperation(
    public val id: String,
    public val emailId: String,
    public val kind: StoredOutboxKind,
    public val values: Set<String>,
    public val createdAtEpochMillis: Long,
    public val attempts: Int = 0,
    public val lastError: String? = null,
)
