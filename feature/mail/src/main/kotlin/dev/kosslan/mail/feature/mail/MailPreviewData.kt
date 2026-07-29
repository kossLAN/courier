package dev.kosslan.mail.feature.mail

import dev.kosslan.mail.core.data.session.UNIFIED_ACCOUNT_ID
import dev.kosslan.mail.core.data.session.UNIFIED_INBOX_MAILBOX_ID
import dev.kosslan.mail.core.model.AccountSummary
import dev.kosslan.mail.core.model.EmailAddress
import dev.kosslan.mail.core.model.EmailAttachment
import dev.kosslan.mail.core.model.EmailBody
import dev.kosslan.mail.core.model.EmailKey
import dev.kosslan.mail.core.model.EmailPage
import dev.kosslan.mail.core.model.EmailSummary
import dev.kosslan.mail.core.model.Mailbox
import dev.kosslan.mail.core.model.MailboxRights
import dev.kosslan.mail.core.model.ThreadKey
import java.time.Instant

internal fun previewInboxState(): MailUiState {
    val inbox = previewMailbox()
    return MailUiState(
        accountId = PREVIEW_ACCOUNT_ID,
        mailboxes =
            listOf(
                inbox,
                previewMailbox("archive", "Archive", "archive", unread = 0),
                previewMailbox("sent", "Sent", "sent", unread = 0),
            ),
        selectedMailboxId = inbox.id,
        page =
            EmailPage(
                emails =
                    listOf(
                        previewEmail(
                            id = "e1",
                            senderName = "Alice Morgan",
                            subject = "Launch notes and the final checklist",
                            preview = "The release candidate looks good. I added comments…",
                            unread = true,
                            flagged = true,
                            attachment = true,
                        ),
                        previewEmail(
                            id = "e2",
                            senderName = "Stalwart Notifications",
                            subject = "Weekly server report",
                            preview = "No delivery errors were recorded this week.",
                        ),
                        previewEmail(
                            id = "e3",
                            senderName = "Diego Santos",
                            subject = "Dinner next Thursday?",
                            preview = "There is a new place close to the station.",
                        ),
                    ),
                queryState = "preview",
                total = 3,
            ),
        now = PREVIEW_NOW,
    )
}

/** The same inbox, merged across two accounts and titled by [isUnified]. */
internal fun previewUnifiedInboxState(): MailUiState {
    val inboxState = previewInboxState()
    val unifiedInbox =
        previewMailbox(id = UNIFIED_INBOX_MAILBOX_ID, name = "", role = "inbox", unread = 5)
    return inboxState.copy(
        accountId = UNIFIED_ACCOUNT_ID,
        mailboxes = listOf(unifiedInbox),
        selectedMailboxId = unifiedInbox.id,
        page =
            inboxState.page.copy(
                emails =
                    inboxState.page.emails.mapIndexed { index, email ->
                        if (index % 2 == 0) email else email.onAccount(PREVIEW_WORK_ACCOUNT_ID)
                    },
            ),
    )
}

private fun EmailSummary.onAccount(localAccountId: String): EmailSummary = copy(
    key = EmailKey(localAccountId, key.id),
    threadKey = ThreadKey(localAccountId, threadKey.id),
)

internal fun previewThreadState(): MailUiState {
    val inboxState = previewInboxState()
    val selected = inboxState.page.emails.first()
    val body =
        EmailBody(
            summary = selected,
            sentAt = selected.receivedAt,
            from = listOf(checkNotNull(selected.sender)),
            to = listOf(EmailAddress("Koss", "person@example.com")),
            cc = emptyList(),
            bcc = emptyList(),
            replyTo = emptyList(),
            sanitizedHtml =
                """
                <p>Hi Koss,</p>
                <p>The release candidate looks good. I added comments to the final checklist.</p>
                <blockquote>Can you verify the Android build before lunch?</blockquote>
                <p>Thanks,<br><strong>Alice</strong></p>
                """.trimIndent(),
            plainText = null,
            attachments =
                listOf(
                    EmailAttachment(
                        localAccountId = selected.localAccountId,
                        blobId = "blob-1",
                        type = "application/pdf",
                        name = "release-checklist.pdf",
                        size = 48_210,
                        disposition = "attachment",
                        contentId = null,
                    ),
                ),
            rawBlobId = "raw-1",
        )
    return inboxState.copy(
        thread =
            ThreadUiState(
                selectedSummary = selected,
                bodies = listOf(body),
                isLoading = false,
            ),
    )
}

internal fun previewOfflineInboxState(): MailUiState =
    previewInboxState().copy(isOnline = false, pendingMutationCount = 2)

internal fun previewAccounts(): List<AccountSummary> = listOf(
    AccountSummary(
        id = "person@example.com@mail.example.com",
        serverUrl = "https://mail.example.com",
        username = "person@example.com",
        displayName = "Personal",
        email = "person@example.com",
        lastLoginAtEpochMillis = 1L,
        isConnected = true,
        hasError = false,
        isDefault = true,
    ),
    AccountSummary(
        id = "work@example.com@mail.example.com",
        serverUrl = "https://mail.example.com",
        username = "work@example.com",
        displayName = "Work",
        email = "work@example.com",
        lastLoginAtEpochMillis = 1L,
        isConnected = true,
        hasError = false,
    ),
    // Errored account so previews and goldens exercise the status row.
    AccountSummary(
        id = "backup@example.com@mail.example.com",
        serverUrl = "https://mail.example.com",
        username = "backup@example.com",
        displayName = "Backup",
        email = "backup@example.com",
        lastLoginAtEpochMillis = 1L,
        isConnected = false,
        hasError = true,
    ),
)

private fun previewMailbox(
    id: String = "inbox",
    name: String = "Inbox",
    role: String = "inbox",
    unread: Int = 2,
): Mailbox = Mailbox(
    id = id,
    name = name,
    parentId = null,
    role = role,
    sortOrder = 0,
    totalEmails = 24,
    unreadEmails = unread,
    totalThreads = 21,
    unreadThreads = unread,
    myRights = MailboxRights(mayReadItems = true),
    isSubscribed = true,
)

private fun previewEmail(
    id: String,
    senderName: String,
    subject: String,
    preview: String,
    unread: Boolean = false,
    flagged: Boolean = false,
    attachment: Boolean = false,
): EmailSummary {
    val keywords =
        buildSet {
            if (!unread) {
                add("\$seen")
            }
            if (flagged) {
                add("\$flagged")
            }
        }
    return EmailSummary(
        key = EmailKey(PREVIEW_ACCOUNT_ID, id),
        threadKey = ThreadKey(PREVIEW_ACCOUNT_ID, "thread-$id"),
        mailboxIds = setOf("inbox"),
        keywords = keywords,
        size = 12_400,
        receivedAt = Instant.parse(
            "2026-07-23T14:15:00Z",
        ).minusSeconds(id.last().digitToInt() * PREVIEW_INTERVAL_SECONDS),
        sender = EmailAddress(senderName, "sender@example.com"),
        recipients = listOf("person@example.com"),
        subject = subject,
        preview = preview,
        hasAttachment = attachment,
    )
}

private const val PREVIEW_ACCOUNT_ID: String = "person@example.com@mail.example.com"
private const val PREVIEW_WORK_ACCOUNT_ID: String = "person@work.example@mail.work.example"
private val PREVIEW_NOW: Instant = Instant.parse("2026-07-23T16:00:00Z")
private const val PREVIEW_INTERVAL_SECONDS: Long = 900L
