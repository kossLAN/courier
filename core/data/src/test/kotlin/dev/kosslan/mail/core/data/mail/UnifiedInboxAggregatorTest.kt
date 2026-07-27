package dev.kosslan.mail.core.data.mail

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.model.AccountSummary
import dev.kosslan.mail.core.model.EmailAddress
import dev.kosslan.mail.core.model.EmailAttachment
import dev.kosslan.mail.core.model.EmailBody
import dev.kosslan.mail.core.model.EmailPage
import dev.kosslan.mail.core.model.EmailSummary
import dev.kosslan.mail.core.model.EmailThread
import dev.kosslan.mail.core.model.Mailbox
import dev.kosslan.mail.core.model.MailboxRights
import dev.kosslan.mail.core.model.UnifiedEmailSummary
import java.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class UnifiedInboxAggregatorTest {
    @Test
    fun `merges newest first while preserving account attribution`() {
        val older = unified("account-b", "Bob", email("shared-id", 100))
        val newer = unified("account-a", "Alice", email("shared-id", 200))

        val merged = mergeUnifiedInbox(listOf(listOf(older), listOf(newer)))

        assertEquals(listOf("account-a", "account-b"), merged.map { it.accountId })
        assertEquals(listOf("Alice", "Bob"), merged.map { it.accountName })
        assertEquals(listOf("shared-id", "shared-id"), merged.map { it.email.id })
    }

    @Test
    fun `equal timestamps have deterministic account and email ordering`() {
        val entries =
            listOf(
                unified("b", "B", email("2", 100)),
                unified("a", "A", email("2", 100)),
                unified("a", "A", email("1", 100)),
            )

        val merged = mergeUnifiedInbox(listOf(entries))

        assertEquals(listOf("a:1", "a:2", "b:2"), merged.map { "${it.accountId}:${it.email.id}" })
    }

    @Test
    fun `observes only the mailbox carrying each accounts inbox role`() = runTest {
        val repository =
            UnifiedFakeMailRepository(
                mailboxes = listOf(mailbox("archive", "archive")),
                page = EmailPage(listOf(email("message", 100)), "query", 1),
            )
        val sources =
            MutableStateFlow(
                listOf(
                    UnifiedInboxSource(
                        account = account("personal"),
                        repository = repository,
                    ),
                ),
            )
        val observed =
            async {
                UnifiedInboxAggregator(sources)
                    .observe()
                    .first { it.isNotEmpty() }
            }

        repository.mailboxes.value = listOf(mailbox("primary", "inbox"))

        assertEquals(
            "personal:message",
            observed.await().single().let {
                "${it.accountId}:${it.email.id}"
            },
        )
    }
}

private fun unified(accountId: String, name: String, email: EmailSummary): UnifiedEmailSummary =
    UnifiedEmailSummary(
        accountId = accountId,
        accountName = name,
        accountEmail = "$accountId@example.com",
        email = email,
    )

private fun email(id: String, receivedAt: Long): EmailSummary = EmailSummary(
    id = id,
    threadId = "thread-$id",
    mailboxIds = setOf("inbox"),
    keywords = emptySet(),
    sender = EmailAddress("Sender", "sender@example.com"),
    recipients = emptyList(),
    subject = "Subject $id",
    preview = "Preview",
    receivedAt = Instant.ofEpochMilli(receivedAt),
    size = 100,
    hasAttachment = false,
)

private fun account(id: String): AccountSummary = AccountSummary(
    id = id,
    serverUrl = "https://mail.example.com",
    username = "$id@example.com",
    displayName = id,
    email = "$id@example.com",
    lastLoginAtEpochMillis = 1L,
    isConnected = true,
    hasError = false,
)

private fun mailbox(id: String, role: String): Mailbox = Mailbox(
    id = id,
    name = id,
    parentId = null,
    role = role,
    sortOrder = 0,
    totalEmails = 1,
    unreadEmails = 1,
    totalThreads = 1,
    unreadThreads = 1,
    myRights = MailboxRights(mayReadItems = true),
    isSubscribed = true,
)

@Suppress("TooManyFunctions") // Test fake implements the complete repository boundary.
private class UnifiedFakeMailRepository(mailboxes: List<Mailbox>, private val page: EmailPage) :
    MailRepository {
    val mailboxes = MutableStateFlow(mailboxes)

    override fun observeMailboxes(): Flow<List<Mailbox>> = mailboxes

    override suspend fun refreshMailboxes(): AppResult<Unit> = AppResult.Success(Unit)

    override fun observeEmails(mailboxId: String): Flow<EmailPage> = flowOf(page)

    override suspend fun refreshEmails(
        mailboxId: String,
        position: Int,
        limit: Int,
    ): AppResult<Unit> = AppResult.Success(Unit)

    override fun observePendingMutationCount(): Flow<Int> = flowOf(0)

    override fun observeIsOnline(): Flow<Boolean> = flowOf(true)

    override suspend fun setSeen(emailId: String, seen: Boolean): AppResult<MailMutationResult> =
        error("Not used")

    override suspend fun setFlagged(
        emailId: String,
        flagged: Boolean,
    ): AppResult<MailMutationResult> = error("Not used")

    override suspend fun moveEmail(
        emailId: String,
        targetMailboxIds: Set<String>,
    ): AppResult<MailMutationResult> = error("Not used")

    override suspend fun destroyEmail(emailId: String): AppResult<MailMutationResult> =
        error("Not used")

    override suspend fun undoLastMove(): AppResult<MailMutationResult> = error("Not used")

    override suspend fun flushPendingMutations(): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun emailBody(emailId: String): AppResult<EmailBody> = error("Not used")

    override suspend fun thread(threadId: String): AppResult<EmailThread> = error("Not used")

    override suspend fun downloadAttachment(
        attachment: EmailAttachment,
    ): AppResult<DownloadedAttachment> = error("Not used")
}
