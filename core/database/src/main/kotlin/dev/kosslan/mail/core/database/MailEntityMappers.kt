package dev.kosslan.mail.core.database

import org.json.JSONArray

internal fun StoredMailbox.toEntity(): MailboxEntity = MailboxEntity(
    id = id,
    name = name,
    parentId = parentId,
    role = role,
    sortOrder = sortOrder,
    totalEmails = totalEmails,
    unreadEmails = unreadEmails,
    totalThreads = totalThreads,
    unreadThreads = unreadThreads,
    mayReadItems = mayReadItems,
    mayAddItems = mayAddItems,
    mayRemoveItems = mayRemoveItems,
    maySetSeen = maySetSeen,
    maySetKeywords = maySetKeywords,
    mayCreateChild = mayCreateChild,
    mayRename = mayRename,
    mayDelete = mayDelete,
    maySubmit = maySubmit,
    isSubscribed = isSubscribed,
)

internal fun MailboxEntity.toStored(): StoredMailbox = StoredMailbox(
    id = id,
    name = name,
    parentId = parentId,
    role = role,
    sortOrder = sortOrder,
    totalEmails = totalEmails,
    unreadEmails = unreadEmails,
    totalThreads = totalThreads,
    unreadThreads = unreadThreads,
    mayReadItems = mayReadItems,
    mayAddItems = mayAddItems,
    mayRemoveItems = mayRemoveItems,
    maySetSeen = maySetSeen,
    maySetKeywords = maySetKeywords,
    mayCreateChild = mayCreateChild,
    mayRename = mayRename,
    mayDelete = mayDelete,
    maySubmit = maySubmit,
    isSubscribed = isSubscribed,
)

internal fun StoredEmail.toEntity(): EmailEntity = EmailEntity(
    id = id,
    threadId = threadId,
    mailboxIdsJson = mailboxIds.toJson(),
    keywordsJson = keywords.toJson(),
    size = size,
    receivedAtEpochMillis = receivedAtEpochMillis,
    senderName = senderName,
    senderEmail = senderEmail,
    recipientsJson = recipients.toJson(),
    subject = subject,
    preview = preview,
    hasAttachment = hasAttachment,
)

internal fun EmailEntity.toStored(): StoredEmail = StoredEmail(
    id = id,
    threadId = threadId,
    mailboxIds = mailboxIdsJson.fromJson().toSet(),
    keywords = keywordsJson.fromJson().toSet(),
    size = size,
    receivedAtEpochMillis = receivedAtEpochMillis,
    senderName = senderName,
    senderEmail = senderEmail,
    recipients = recipientsJson.fromJson(),
    subject = subject,
    preview = preview,
    hasAttachment = hasAttachment,
)

internal fun StoredEmailBody.toEntity(): EmailBodyEntity = EmailBodyEntity(
    emailId = emailId,
    payloadJson = payloadJson,
    sanitizedHtml = sanitizedHtml,
    plainText = plainText,
    cachedAtEpochMillis = cachedAtEpochMillis,
    lastAccessedAtEpochMillis = lastAccessedAtEpochMillis,
)

internal fun EmailBodyEntity.toStored(): StoredEmailBody = StoredEmailBody(
    emailId = emailId,
    payloadJson = payloadJson,
    sanitizedHtml = sanitizedHtml,
    plainText = plainText,
    cachedAtEpochMillis = cachedAtEpochMillis,
    lastAccessedAtEpochMillis = lastAccessedAtEpochMillis,
)

internal fun StoredThread.toEntity(): ThreadEntity = ThreadEntity(
    id = id,
    emailIdsJson = emailIds.toJson(),
)

internal fun ThreadEntity.toStored(): StoredThread = StoredThread(
    id = id,
    emailIds = emailIdsJson.fromJson(),
)

internal fun Collection<String>.toJson(): String = JSONArray(this).toString()

internal fun String.fromJson(): List<String> {
    val array = JSONArray(this)
    return List(array.length()) { index -> array.getString(index) }
}
