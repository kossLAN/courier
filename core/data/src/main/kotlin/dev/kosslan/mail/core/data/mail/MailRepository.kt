package dev.kosslan.mail.core.data.mail

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.model.EmailAttachment
import dev.kosslan.mail.core.model.EmailBody
import dev.kosslan.mail.core.model.EmailKey
import dev.kosslan.mail.core.model.EmailPage
import dev.kosslan.mail.core.model.EmailThread
import dev.kosslan.mail.core.model.Mailbox
import dev.kosslan.mail.core.model.ThreadKey
import kotlinx.coroutines.flow.Flow

/** Cache-first read operations for one connected mail account. */
@Suppress("TooManyFunctions") // Cohesive account mail API.
public interface MailRepository {
    /** Observes the complete cached mailbox snapshot. */
    public fun observeMailboxes(): Flow<List<Mailbox>>

    /** Fetches and atomically caches the current mailbox snapshot. */
    public suspend fun refreshMailboxes(): AppResult<Unit>

    /** Observes the cached server-ordered page for [mailboxId]. */
    public fun observeEmails(mailboxId: String): Flow<EmailPage>

    /**
     * Fetches and caches one server query page for [mailboxId].
     *
     * An implementation that merges several accounts has no single cursor to
     * seek, so it reads [position] only as rebuild-from-the-top versus append.
     */
    public suspend fun refreshEmails(
        mailboxId: String,
        position: Int = 0,
        limit: Int = DEFAULT_EMAIL_PAGE_SIZE,
    ): AppResult<Unit>

    /** Observes durable optimistic operations waiting for server convergence. */
    public fun observePendingMutationCount(): Flow<Int>

    /** Observes whether Android currently has a validated internet connection. */
    public fun observeIsOnline(): Flow<Boolean>

    /** Optimistically marks one email read or unread. */
    public suspend fun setSeen(email: EmailKey, seen: Boolean): AppResult<MailMutationResult>

    /** Optimistically flags or unflags one email. */
    public suspend fun setFlagged(email: EmailKey, flagged: Boolean): AppResult<MailMutationResult>

    /** Optimistically replaces one email's complete mailbox membership. */
    public suspend fun moveEmail(
        email: EmailKey,
        targetMailboxIds: Set<String>,
    ): AppResult<MailMutationResult>

    /**
     * Optimistically moves one email to the junk mailbox of the account that
     * owns it. Fails when that account advertises no junk mailbox.
     */
    public suspend fun moveToJunk(email: EmailKey): AppResult<MailMutationResult>

    /** Optimistically destroys one email permanently. */
    public suspend fun destroyEmail(email: EmailKey): AppResult<MailMutationResult>

    /** Restores the mailbox membership captured by the most recent move. */
    public suspend fun undoLastMove(): AppResult<MailMutationResult>

    /** Replays durable optimistic mutations in oldest-first order. */
    public suspend fun flushPendingMutations(): AppResult<Unit>

    /** Returns a sanitized full email, preferring its cached body. */
    public suspend fun emailBody(email: EmailKey): AppResult<EmailBody>

    /** Returns a server-ordered thread, preferring its cached ordering. */
    public suspend fun thread(thread: ThreadKey): AppResult<EmailThread>

    /** Downloads [attachment] with authenticated JMAP transport. */
    public suspend fun downloadAttachment(
        attachment: EmailAttachment,
    ): AppResult<DownloadedAttachment>

    public companion object {
        /** Number of email summaries fetched by the default mailbox query. */
        public const val DEFAULT_EMAIL_PAGE_SIZE: Int = 25
    }
}

/** Attachment bytes and the safe filename proposed to Android's document picker. */
public data class DownloadedAttachment(
    public val name: String,
    public val type: String,
    public val bytes: ByteArray,
)

/** Whether a successful optimistic mutation reached the server immediately. */
public data class MailMutationResult(public val queued: Boolean)
