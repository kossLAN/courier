package dev.kosslan.mail.core.data.mail

import dev.kosslan.mail.core.database.StoredEmail
import dev.kosslan.mail.core.database.StoredEmailPage
import dev.kosslan.mail.core.database.StoredMailbox
import dev.kosslan.mail.core.database.StoredThread
import dev.kosslan.mail.core.jmap.EmailDto
import dev.kosslan.mail.core.jmap.MailboxDto
import dev.kosslan.mail.core.model.EmailAddress
import dev.kosslan.mail.core.model.EmailKey
import dev.kosslan.mail.core.model.EmailPage
import dev.kosslan.mail.core.model.EmailSummary
import dev.kosslan.mail.core.model.EmailThread
import dev.kosslan.mail.core.model.Mailbox
import dev.kosslan.mail.core.model.MailboxRights
import dev.kosslan.mail.core.model.ThreadKey
import java.time.Instant

internal fun MailboxDto.toStored(): StoredMailbox = StoredMailbox(
    id = id,
    name = name,
    parentId = parentId,
    role = role,
    sortOrder = sortOrder,
    totalEmails = totalEmails,
    unreadEmails = unreadEmails,
    totalThreads = totalThreads,
    unreadThreads = unreadThreads,
    mayReadItems = myRights.mayReadItems,
    mayAddItems = myRights.mayAddItems,
    mayRemoveItems = myRights.mayRemoveItems,
    maySetSeen = myRights.maySetSeen,
    maySetKeywords = myRights.maySetKeywords,
    mayCreateChild = myRights.mayCreateChild,
    mayRename = myRights.mayRename,
    mayDelete = myRights.mayDelete,
    maySubmit = myRights.maySubmit,
    isSubscribed = isSubscribed,
)

internal fun StoredMailbox.toDomain(): Mailbox = Mailbox(
    id = id,
    name = name,
    parentId = parentId,
    role = role,
    sortOrder = sortOrder,
    totalEmails = totalEmails,
    unreadEmails = unreadEmails,
    totalThreads = totalThreads,
    unreadThreads = unreadThreads,
    myRights =
        MailboxRights(
            mayReadItems = mayReadItems,
            mayAddItems = mayAddItems,
            mayRemoveItems = mayRemoveItems,
            maySetSeen = maySetSeen,
            maySetKeywords = maySetKeywords,
            mayCreateChild = mayCreateChild,
            mayRename = mayRename,
            mayDelete = mayDelete,
            maySubmit = maySubmit,
        ),
    isSubscribed = isSubscribed,
)

internal fun EmailDto.toStored(): StoredEmail = StoredEmail(
    id = id,
    threadId = threadId,
    mailboxIds = mailboxIds.enabledKeys(),
    keywords = keywords.enabledKeys(),
    size = size,
    receivedAtEpochMillis = Instant.parse(receivedAt).toEpochMilli(),
    senderName = from?.firstOrNull()?.name,
    senderEmail = from?.firstOrNull()?.email,
    recipients = to.orEmpty().map { it.email },
    subject = subject,
    preview = preview,
    hasAttachment = hasAttachment,
)

internal fun StoredEmail.toDomain(localAccountId: String): EmailSummary = EmailSummary(
    key = EmailKey(localAccountId, id),
    threadKey = ThreadKey(localAccountId, threadId),
    mailboxIds = mailboxIds,
    keywords = keywords,
    size = size,
    receivedAt = Instant.ofEpochMilli(receivedAtEpochMillis),
    sender = senderEmail?.let { EmailAddress(senderName, it) },
    recipients = recipients,
    subject = subject,
    preview = preview,
    hasAttachment = hasAttachment,
)

internal fun StoredEmailPage.toDomain(localAccountId: String): EmailPage = EmailPage(
    emails = emails.map { email -> email.toDomain(localAccountId) },
    queryState = queryState,
    total = total,
)

internal fun StoredThread.toDomain(): EmailThread = EmailThread(id, emailIds)

private fun Map<String, Boolean>.enabledKeys(): Set<String> =
    filterValues { enabled -> enabled }.keys
