package dev.kosslan.mail.feature.mail

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.mail.MailRepository
import dev.kosslan.mail.core.data.session.AccountSessionManager
import dev.kosslan.mail.core.data.session.UNIFIED_ACCOUNT_ID
import dev.kosslan.mail.core.model.EmailKey
import dev.kosslan.mail.core.model.EmailSummary
import dev.kosslan.mail.core.model.Mailbox
import dev.kosslan.mail.core.model.ThreadKey
import java.time.Instant

internal fun MailDeepLink.toEmailSummary(
    localAccountId: String,
    receivedAt: Instant,
): EmailSummary = EmailSummary(
    key = EmailKey(localAccountId, emailId),
    threadKey = ThreadKey(localAccountId, threadId),
    mailboxIds = emptySet(),
    keywords = emptySet(),
    size = 0L,
    receivedAt = receivedAt,
    sender = null,
    recipients = emptyList(),
    subject = subject,
    preview = null,
    hasAttachment = false,
)

internal fun List<Mailbox>.preferredMailbox(): Mailbox? =
    firstOrNull { it.role == "inbox" } ?: firstOrNull()

/** The merged inbox reads through one routing repository, not a session. */
internal fun AccountSessionManager.mailRepositoryFor(accountId: String): MailRepository? =
    if (accountId == UNIFIED_ACCOUNT_ID) unifiedMailRepository() else mailRepository(accountId)

internal fun <Value> AppResult<Value>.failureError(): MailError? =
    (this as? AppResult.Failure)?.error?.toMailError()

internal fun AppError.toMailError(): MailError = when (this) {
    is AppError.Authentication -> MailError.AUTHENTICATION
    is AppError.Network, AppError.Offline -> MailError.NETWORK
    is AppError.RateLimited -> MailError.RATE_LIMITED
    is AppError.Storage -> MailError.STORAGE
    is AppError.Conflict, is AppError.Method, is AppError.Protocol -> MailError.SERVER
}
