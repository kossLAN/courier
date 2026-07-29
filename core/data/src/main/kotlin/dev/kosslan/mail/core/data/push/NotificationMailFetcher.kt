package dev.kosslan.mail.core.data.push

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.common.Clock
import dev.kosslan.mail.core.data.mail.MailRemoteDataSource
import dev.kosslan.mail.core.data.mail.mailResult
import dev.kosslan.mail.core.data.mail.toDomain
import dev.kosslan.mail.core.data.mail.toStored
import dev.kosslan.mail.core.database.AccountMailStore
import dev.kosslan.mail.core.jmap.EmailFilter
import dev.kosslan.mail.core.jmap.EmailGetResult
import dev.kosslan.mail.core.jmap.EmailQueryOptions
import dev.kosslan.mail.core.jmap.EmailQueryResult
import dev.kosslan.mail.core.jmap.MailboxGetResult
import dev.kosslan.mail.core.model.EmailSummary

internal class NotificationMailFetcher(
    private val source: NotificationMailSource,
    private val dedupe: NotificationDedupe,
    private val clock: Clock,
    private val accountId: String,
) {
    /**
     * Returns the unseen inbox mail this device has not announced yet, oldest
     * first, atomically claiming each message so a push and a background check
     * racing each other cannot announce the same mail twice.
     *
     * Mail that arrived longer than [NOTIFICATION_WINDOW_MILLIS] ago is claimed
     * but never returned: the first check after a restore would otherwise
     * announce a backlog the user has already read on another device.
     */
    suspend fun fetchAndClaim(): AppResult<List<EmailSummary>> = mailResult {
        val now = clock.nowEpochMillis()
        dedupe.prune(now - DEDUPE_RETENTION_MILLIS)
        val inbox =
            source
                .mailboxes()
                .list
                .firstOrNull { mailbox -> mailbox.role == INBOX_ROLE }
                ?: return@mailResult emptyList()
        val ids =
            source
                .query(
                    mailboxId = inbox.id,
                    options =
                        EmailQueryOptions(
                            limit = NOTIFICATION_BATCH_LIMIT,
                            filter = EmailFilter.Condition(notKeyword = SEEN_KEYWORD),
                        ),
                ).ids
        if (ids.isEmpty()) {
            return@mailResult emptyList()
        }
        val fetched = source.emails(ids).list.associateBy { email -> email.id }
        ids
            // The query sorts newest first; announce mail in arrival order.
            .reversed()
            .mapNotNull { id -> fetched[id] }
            .map { email -> email.toStored().toDomain(accountId) }
            .filter { email -> dedupe.claim(email.id, now) }
            .filter { email -> now - email.receivedAt.toEpochMilli() <= NOTIFICATION_WINDOW_MILLIS }
    }
}

internal interface NotificationMailSource {
    suspend fun mailboxes(): MailboxGetResult

    suspend fun query(mailboxId: String, options: EmailQueryOptions): EmailQueryResult

    suspend fun emails(ids: List<String>): EmailGetResult
}

internal class JmapNotificationMailSource(private val remote: MailRemoteDataSource) :
    NotificationMailSource {
    override suspend fun mailboxes(): MailboxGetResult = remote.getMailboxes()

    override suspend fun query(mailboxId: String, options: EmailQueryOptions): EmailQueryResult =
        remote.queryEmails(mailboxId, options)

    override suspend fun emails(ids: List<String>): EmailGetResult = remote.getEmails(ids)
}

internal interface NotificationDedupe {
    suspend fun claim(emailId: String, notifiedAtEpochMillis: Long): Boolean

    suspend fun prune(beforeEpochMillis: Long)
}

internal class DatabaseNotificationDedupe(private val store: AccountMailStore) :
    NotificationDedupe {
    override suspend fun claim(emailId: String, notifiedAtEpochMillis: Long): Boolean =
        store.markEmailNotified(emailId, notifiedAtEpochMillis)

    override suspend fun prune(beforeEpochMillis: Long) {
        store.pruneNotifiedEmails(beforeEpochMillis)
    }
}

private const val INBOX_ROLE = "inbox"
private const val SEEN_KEYWORD = "\$seen"
private const val DEDUPE_RETENTION_MILLIS = 90L * 24 * 60 * 60 * 1_000

/**
 * A background check can find several arrivals at once, but a single check must
 * never turn a large unread inbox into a wall of notifications.
 */
private const val NOTIFICATION_BATCH_LIMIT = 10
private const val NOTIFICATION_WINDOW_MILLIS = 24L * 60 * 60 * 1_000
