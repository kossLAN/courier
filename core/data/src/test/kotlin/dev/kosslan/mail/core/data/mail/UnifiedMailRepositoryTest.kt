package dev.kosslan.mail.core.data.mail

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.session.UNIFIED_INBOX_MAILBOX_ID
import dev.kosslan.mail.core.model.EmailAddress
import dev.kosslan.mail.core.model.EmailAttachment
import dev.kosslan.mail.core.model.EmailBody
import dev.kosslan.mail.core.model.EmailKey
import dev.kosslan.mail.core.model.EmailPage
import dev.kosslan.mail.core.model.EmailSummary
import dev.kosslan.mail.core.model.EmailThread
import dev.kosslan.mail.core.model.Mailbox
import dev.kosslan.mail.core.model.MailboxRights
import dev.kosslan.mail.core.model.ThreadKey
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class UnifiedMailRepositoryTest {
    @Test
    fun `the merged inbox is one mailbox summing every account`() = runTest {
        val repository =
            unified(
                PERSONAL to account(unread = 3, total = 10),
                WORK to account(unread = 4, total = 7),
            )

        val mailbox = repository.observeMailboxes().first().single()

        assertEquals(UNIFIED_INBOX_MAILBOX_ID, mailbox.id)
        assertEquals("inbox", mailbox.role)
        assertEquals(7, mailbox.unreadEmails)
        assertEquals(17, mailbox.totalEmails)
    }

    @Test
    fun `inbox pages from every account merge newest first`() = runTest {
        val personal = account(emails = listOf(email("a", at = 300), email("b", at = 100)))
        val work = account(emails = listOf(email("c", at = 200)))
        val repository = unified(PERSONAL to personal, WORK to work)

        val page = repository.observeEmails(UNIFIED_INBOX_MAILBOX_ID).first()

        assertEquals(
            listOf(EmailKey(PERSONAL, "a"), EmailKey(WORK, "c"), EmailKey(PERSONAL, "b")),
            page.emails.map(EmailSummary::key),
        )
    }

    // Two servers routinely mint the same id, so the account has to break the
    // tie or the merged order would depend on map iteration.
    @Test
    fun `equal timestamps order by account then id`() = runTest {
        val personal = account(emails = listOf(email(SHARED_ID, at = 100)))
        val work = account(emails = listOf(email(SHARED_ID, at = 100)))
        val repository = unified(WORK to work, PERSONAL to personal)

        val page = repository.observeEmails(UNIFIED_INBOX_MAILBOX_ID).first()

        assertEquals(
            listOf(EmailKey(PERSONAL, SHARED_ID), EmailKey(WORK, SHARED_ID)),
            page.emails.map(EmailSummary::key),
        )
    }

    @Test
    fun `an account without an inbox role contributes nothing`() = runTest {
        val personal = account(emails = listOf(email("a")))
        val work = RecordingMailRepository(mailboxes = emptyList())
        val repository = unified(PERSONAL to personal, WORK to work)

        val page = repository.observeEmails(UNIFIED_INBOX_MAILBOX_ID).first()

        assertEquals(listOf(EmailKey(PERSONAL, "a")), page.emails.map(EmailSummary::key))
    }

    @Test
    fun `a mailbox other than the merged inbox is empty`() = runTest {
        val repository = unified(PERSONAL to account(emails = listOf(email("a"))))

        assertTrue(repository.observeEmails("inbox").first().emails.isEmpty())
    }

    @Test
    fun `no connected account yields an empty inbox rather than a failure`() = runTest {
        val repository = UnifiedMailRepository(MutableStateFlow(emptyMap()))

        assertEquals(UNIFIED_INBOX_MAILBOX_ID, repository.observeMailboxes().first().single().id)
        assertTrue(repository.observeEmails(UNIFIED_INBOX_MAILBOX_ID).first().emails.isEmpty())
        assertEquals(AppResult.Success(Unit), repository.refreshMailboxes())
        assertEquals(0, repository.observePendingMutationCount().first())
        assertTrue(repository.observeIsOnline().first())
    }

    // The whole point of the merged inbox: a swipe must not reach the wrong
    // server, even when both accounts hold the same id.
    @Test
    fun `a swipe deletes on the account the message came from`() = runTest {
        val personal = account(emails = listOf(email(SHARED_ID)))
        val work = account(emails = listOf(email(SHARED_ID)))
        val repository = unified(PERSONAL to personal, WORK to work)

        repository.destroyEmail(EmailKey(WORK, SHARED_ID))

        assertEquals(emptyList<EmailKey>(), personal.destroyed)
        assertEquals(listOf(EmailKey(WORK, SHARED_ID)), work.destroyed)
    }

    @Test
    fun `keyword changes reach only the owning account`() = runTest {
        val personal = account()
        val work = account()
        val repository = unified(PERSONAL to personal, WORK to work)

        repository.setSeen(EmailKey(PERSONAL, "a"), seen = true)
        repository.setFlagged(EmailKey(WORK, "b"), flagged = true)

        assertEquals(listOf(EmailKey(PERSONAL, "a") to true), personal.seen)
        assertEquals(emptyList<Pair<EmailKey, Boolean>>(), personal.flagged)
        assertEquals(listOf(EmailKey(WORK, "b") to true), work.flagged)
    }

    @Test
    fun `a body and its thread load from the account that owns them`() = runTest {
        val personal = account()
        val work = account()
        val repository = unified(PERSONAL to personal, WORK to work)

        repository.emailBody(EmailKey(WORK, "a"))
        repository.thread(ThreadKey(WORK, "t1"))

        assertEquals(listOf(EmailKey(WORK, "a")), work.bodies)
        assertEquals(listOf(ThreadKey(WORK, "t1")), work.threads)
        assertEquals(emptyList<EmailKey>(), personal.bodies)
    }

    @Test
    fun `an attachment downloads from the account its blob lives on`() = runTest {
        val personal = account()
        val work = account()
        val repository = unified(PERSONAL to personal, WORK to work)

        repository.downloadAttachment(attachment(WORK))

        assertEquals(listOf("blob-1"), work.downloads)
        assertEquals(emptyList<String>(), personal.downloads)
    }

    @Test
    fun `a write for a disconnected account fails instead of reaching another`() = runTest {
        val personal = account()
        val repository = unified(PERSONAL to personal)

        val result = repository.destroyEmail(EmailKey(WORK, "a"))

        assertEquals(
            AppError.Authentication("Account session is not connected"),
            assertInstanceOf(AppResult.Failure::class.java, result).error,
        )
        assertEquals(emptyList<EmailKey>(), personal.destroyed)
    }

    @Test
    fun `undo restores the move on the account that performed it`() = runTest {
        val personal = account()
        val work = account()
        val repository = unified(PERSONAL to personal, WORK to work)

        repository.moveEmail(EmailKey(WORK, "a"), setOf("archive"))
        repository.undoLastMove()

        assertEquals(listOf(EmailKey(WORK, "a") to setOf("archive")), work.moved)
        assertEquals(1, work.undoCalls)
        assertEquals(0, personal.undoCalls)
    }

    @Test
    fun `junk move routes to the owning account and arms its undo`() = runTest {
        val personal = account()
        val work = account()
        val repository = unified(PERSONAL to personal, WORK to work)

        repository.moveToJunk(EmailKey(WORK, "a"))
        repository.undoLastMove()

        assertEquals(listOf(EmailKey(WORK, "a")), work.junked)
        assertEquals(emptyList<EmailKey>(), personal.junked)
        assertEquals(1, work.undoCalls)
        assertEquals(0, personal.undoCalls)
    }

    @Test
    fun `undo without a move through the merged inbox fails`() = runTest {
        val personal = account()
        val repository = unified(PERSONAL to personal)

        val result = repository.undoLastMove()

        assertEquals(
            AppError.Conflict("There is no move to undo"),
            assertInstanceOf(AppResult.Failure::class.java, result).error,
        )
        assertEquals(0, personal.undoCalls)
    }

    @Test
    fun `the merged total sums every account so more pages stay reachable`() = runTest {
        val personal = account(emails = listOf(email("a")), total = 10)
        val work = account(emails = listOf(email("b")), total = 5)
        val repository = unified(PERSONAL to personal, WORK to work)

        val page = repository.observeEmails(UNIFIED_INBOX_MAILBOX_ID).first()

        assertEquals(15, page.total)
        assertEquals(2, page.emails.size)
    }

    @Test
    fun `refreshing from position zero rebuilds every account's window`() = runTest {
        val personal = account(emails = listOf(email("a")), total = 10)
        val work = account(emails = listOf(email("b")), total = 5)
        val repository = unified(PERSONAL to personal, WORK to work)

        repository.refreshEmails(UNIFIED_INBOX_MAILBOX_ID, position = 0, limit = 25)

        assertEquals(listOf(0), personal.refreshedPositions)
        assertEquals(listOf(0), work.refreshedPositions)
    }

    @Test
    fun `loading more asks only the accounts that still have unfetched mail`() = runTest {
        val personal = account(emails = listOf(email("a")), total = 10)
        val exhausted = account(emails = listOf(email("b")), total = 1)
        val repository = unified(PERSONAL to personal, WORK to exhausted)

        // The caller's position counts merged rows, which belongs to neither
        // account: each one continues from its own cached window instead.
        repository.refreshEmails(UNIFIED_INBOX_MAILBOX_ID, position = 2, limit = 25)

        assertEquals(listOf(1), personal.refreshedPositions)
        assertEquals(emptyList<Int>(), exhausted.refreshedPositions)
    }

    @Test
    fun `every account refreshes even when one of them fails`() = runTest {
        val failing = account(refreshFailure = AppError.Network("offline"))
        val healthy = account()
        val repository = unified(PERSONAL to failing, WORK to healthy)

        val result = repository.refreshMailboxes()

        assertEquals(
            AppError.Network("offline"),
            assertInstanceOf(AppResult.Failure::class.java, result).error,
        )
        assertEquals(1, healthy.mailboxRefreshCalls)
    }

    @Test
    fun `pending mutations sum and the inbox is offline when any account is`() = runTest {
        val personal = account(pending = 2, online = true)
        val work = account(pending = 3, online = false)
        val repository = unified(PERSONAL to personal, WORK to work)

        assertEquals(5, repository.observePendingMutationCount().first())
        assertEquals(false, repository.observeIsOnline().first())
    }
}

private fun unified(vararg sources: Pair<String, RecordingMailRepository>): UnifiedMailRepository =
    UnifiedMailRepository(
        MutableStateFlow(
            sources.associate { (accountId, repository) ->
                accountId to repository.boundTo(accountId) as MailRepository
            },
        ),
    )

private fun account(
    emails: List<EmailSummary> = emptyList(),
    total: Int = emails.size,
    unread: Int = 0,
    online: Boolean = true,
    pending: Int = 0,
    refreshFailure: AppError? = null,
): RecordingMailRepository = RecordingMailRepository(
    mailboxes = listOf(inboxMailbox(unread = unread, total = total)),
    page = EmailPage(emails = emails, queryState = "query", total = total),
    online = online,
    pending = pending,
    refreshFailure = refreshFailure,
)

private fun inboxMailbox(unread: Int, total: Int): Mailbox = Mailbox(
    id = "inbox",
    name = "Inbox",
    parentId = null,
    role = "inbox",
    sortOrder = 0,
    totalEmails = total,
    unreadEmails = unread,
    totalThreads = total,
    unreadThreads = unread,
    myRights = MailboxRights(mayReadItems = true),
    isSubscribed = true,
)

private fun email(id: String, at: Long = 100): EmailSummary = EmailSummary(
    // The owning account is stamped by the account's own repository, so the
    // fixture leaves it blank and each source scopes it below.
    key = EmailKey("", id),
    threadKey = ThreadKey("", "thread-$id"),
    mailboxIds = setOf("inbox"),
    keywords = emptySet(),
    size = 10,
    receivedAt = Instant.ofEpochMilli(at),
    sender = EmailAddress("Alice", "alice@example.com"),
    recipients = emptyList(),
    subject = "Subject $id",
    preview = null,
    hasAttachment = false,
)

private fun attachment(localAccountId: String): EmailAttachment = EmailAttachment(
    localAccountId = localAccountId,
    blobId = "blob-1",
    type = "application/pdf",
    name = "report.pdf",
    size = 10,
    disposition = "attachment",
    contentId = null,
)

@Suppress("TooManyFunctions") // Records the whole MailRepository surface.
private class RecordingMailRepository(
    private val mailboxes: List<Mailbox> = emptyList(),
    private val page: EmailPage = EmailPage(emptyList(), "", 0),
    private val online: Boolean = true,
    private val pending: Int = 0,
    private val refreshFailure: AppError? = null,
) : MailRepository {
    val destroyed = mutableListOf<EmailKey>()
    val seen = mutableListOf<Pair<EmailKey, Boolean>>()
    val flagged = mutableListOf<Pair<EmailKey, Boolean>>()
    val moved = mutableListOf<Pair<EmailKey, Set<String>>>()
    val junked = mutableListOf<EmailKey>()
    val bodies = mutableListOf<EmailKey>()
    val threads = mutableListOf<ThreadKey>()
    val downloads = mutableListOf<String>()
    val refreshedPositions = mutableListOf<Int>()
    var undoCalls: Int = 0
        private set
    var mailboxRefreshCalls: Int = 0
        private set

    /** Each account stamps its own id, exactly as the real repository does. */
    private var localAccountId: String = ""

    override fun observeMailboxes(): Flow<List<Mailbox>> = MutableStateFlow(mailboxes)

    override suspend fun refreshMailboxes(): AppResult<Unit> {
        mailboxRefreshCalls++
        return refreshFailure?.let { AppResult.Failure(it) } ?: AppResult.Success(Unit)
    }

    override fun observeEmails(mailboxId: String): Flow<EmailPage> = MutableStateFlow(
        page.copy(emails = page.emails.map { it.scopedTo(localAccountId) }),
    )

    override suspend fun refreshEmails(
        mailboxId: String,
        position: Int,
        limit: Int,
    ): AppResult<Unit> {
        refreshedPositions += position
        return AppResult.Success(Unit)
    }

    override fun observePendingMutationCount(): Flow<Int> = MutableStateFlow(pending)

    override fun observeIsOnline(): Flow<Boolean> = MutableStateFlow(online)

    override suspend fun setSeen(email: EmailKey, seen: Boolean): AppResult<MailMutationResult> {
        this.seen += email to seen
        return AppResult.Success(MailMutationResult(queued = false))
    }

    override suspend fun setFlagged(
        email: EmailKey,
        flagged: Boolean,
    ): AppResult<MailMutationResult> {
        this.flagged += email to flagged
        return AppResult.Success(MailMutationResult(queued = false))
    }

    override suspend fun moveEmail(
        email: EmailKey,
        targetMailboxIds: Set<String>,
    ): AppResult<MailMutationResult> {
        moved += email to targetMailboxIds
        return AppResult.Success(MailMutationResult(queued = false))
    }

    override suspend fun moveToJunk(email: EmailKey): AppResult<MailMutationResult> {
        junked += email
        return AppResult.Success(MailMutationResult(queued = false))
    }

    override suspend fun destroyEmail(email: EmailKey): AppResult<MailMutationResult> {
        destroyed += email
        return AppResult.Success(MailMutationResult(queued = false))
    }

    override suspend fun undoLastMove(): AppResult<MailMutationResult> {
        undoCalls++
        return AppResult.Success(MailMutationResult(queued = false))
    }

    override suspend fun flushPendingMutations(): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun emailBody(email: EmailKey): AppResult<EmailBody> {
        bodies += email
        return AppResult.Failure(AppError.Protocol("Not used"))
    }

    override suspend fun thread(thread: ThreadKey): AppResult<EmailThread> {
        threads += thread
        return AppResult.Failure(AppError.Protocol("Not used"))
    }

    override suspend fun downloadAttachment(
        attachment: EmailAttachment,
    ): AppResult<DownloadedAttachment> {
        downloads += attachment.blobId
        return AppResult.Failure(AppError.Protocol("Not used"))
    }

    fun boundTo(localAccountId: String): RecordingMailRepository = apply {
        this.localAccountId = localAccountId
    }
}

private fun EmailSummary.scopedTo(localAccountId: String): EmailSummary = copy(
    key = EmailKey(localAccountId, key.id),
    threadKey = ThreadKey(localAccountId, threadKey.id),
)

private const val PERSONAL = "person@example.com@mail.example.com"
private const val WORK = "person@work.example@mail.work.example"
private const val SHARED_ID = "shared-id"
