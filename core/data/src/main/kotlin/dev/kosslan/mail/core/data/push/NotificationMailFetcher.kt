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
    suspend fun fetchAndClaim(): AppResult<EmailSummary?> = mailResult {
        dedupe.prune(clock.nowEpochMillis() - DEDUPE_RETENTION_MILLIS)
        val inbox =
            source
                .mailboxes()
                .list
                .firstOrNull { mailbox -> mailbox.role == INBOX_ROLE }
                ?: return@mailResult null
        val query =
            source.query(
                mailboxId = inbox.id,
                options =
                    EmailQueryOptions(
                        limit = 1,
                        filter = EmailFilter.Condition(notKeyword = SEEN_KEYWORD),
                    ),
            )
        val emailId = query.ids.firstOrNull() ?: return@mailResult null
        val email =
            source
                .emails(listOf(emailId))
                .list
                .firstOrNull { it.id == emailId }
                ?: return@mailResult null
        if (dedupe.claim(emailId, clock.nowEpochMillis())) {
            email.toStored().toDomain(accountId)
        } else {
            null
        }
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
