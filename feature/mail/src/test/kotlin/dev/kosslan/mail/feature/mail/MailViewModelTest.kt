package dev.kosslan.mail.feature.mail

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.common.Clock
import dev.kosslan.mail.core.data.auth.AccountCredentials
import dev.kosslan.mail.core.data.avatar.SenderFaviconRepository
import dev.kosslan.mail.core.data.mail.AttachmentDocumentWriter
import dev.kosslan.mail.core.data.mail.DownloadedAttachment
import dev.kosslan.mail.core.data.mail.MailMutationResult
import dev.kosslan.mail.core.data.mail.MailRepository
import dev.kosslan.mail.core.data.session.AccountSessionManager
import dev.kosslan.mail.core.data.session.AccountSessionState
import dev.kosslan.mail.core.data.settings.SettingsRepository
import dev.kosslan.mail.core.model.AccountSettingsOverrides
import dev.kosslan.mail.core.model.AccountSummary
import dev.kosslan.mail.core.model.AppSettings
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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MailViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `conversation renders before inline resources finish downloading`() = runTest(dispatcher) {
        val repository = BlockingInlineRepository()
        val viewModel =
            MailViewModel(
                accountSessionManager = FakeMailSessionManager(repository),
                clock = Clock { NOW },
                attachmentDocumentWriter = AttachmentDocumentWriter { _, _ ->
                    AppResult.Success(Unit)
                },
                settingsRepository = MailTestSettingsRepository(),
                senderFaviconRepository = SenderFaviconRepository { null },
            )

        viewModel.onAction(MailAction.AccountChanged(ACCOUNT_ID))
        runCurrent()
        viewModel.onAction(MailAction.EmailSelected(repository.summary))
        runCurrent()

        assertTrue(repository.downloadStarted.isCompleted)
        assertFalse(checkNotNull(viewModel.state.value.thread).isLoading)
        assertEquals(
            listOf(repository.summary.id),
            checkNotNull(viewModel.state.value.thread).bodies.map { it.summary.id },
        )

        repository.completeDownload()
        advanceUntilIdle()
    }

    @Test
    fun `mark unread asks the repository to clear the seen keyword`() = runTest(dispatcher) {
        val repository = BlockingInlineRepository()
        val viewModel =
            MailViewModel(
                accountSessionManager = FakeMailSessionManager(repository),
                clock = Clock { NOW },
                attachmentDocumentWriter = AttachmentDocumentWriter { _, _ ->
                    AppResult.Success(Unit)
                },
                settingsRepository = MailTestSettingsRepository(),
                senderFaviconRepository = SenderFaviconRepository { null },
            )

        viewModel.onAction(MailAction.AccountChanged(ACCOUNT_ID))
        runCurrent()
        viewModel.onAction(MailAction.MarkUnread(repository.summary))
        advanceUntilIdle()

        assertEquals(repository.summary.id to false, repository.lastSeenChange)
    }

    @Test
    fun `opening a conversation marks the selected email read`() = runTest(dispatcher) {
        val repository = BlockingInlineRepository()
        val viewModel =
            MailViewModel(
                accountSessionManager = FakeMailSessionManager(repository),
                clock = Clock { NOW },
                attachmentDocumentWriter = AttachmentDocumentWriter { _, _ ->
                    AppResult.Success(Unit)
                },
                settingsRepository = MailTestSettingsRepository(),
                senderFaviconRepository = SenderFaviconRepository { null },
            )

        viewModel.onAction(MailAction.AccountChanged(ACCOUNT_ID))
        runCurrent()
        viewModel.onAction(MailAction.EmailSelected(repository.summary))
        runCurrent()

        assertEquals(repository.summary.id to true, repository.lastSeenChange)
        assertFalse(checkNotNull(viewModel.state.value.thread).selectedSummary.isUnread)

        repository.completeDownload()
        advanceUntilIdle()
    }

    @Test
    fun `mark read and unread toggle the open thread's cached seen state`() = runTest(dispatcher) {
        val repository = BlockingInlineRepository()
        val viewModel =
            MailViewModel(
                accountSessionManager = FakeMailSessionManager(repository),
                clock = Clock { NOW },
                attachmentDocumentWriter = AttachmentDocumentWriter { _, _ ->
                    AppResult.Success(Unit)
                },
                settingsRepository = MailTestSettingsRepository(),
                senderFaviconRepository = SenderFaviconRepository { null },
            )
        viewModel.onAction(MailAction.AccountChanged(ACCOUNT_ID))
        runCurrent()
        viewModel.onAction(MailAction.EmailSelected(repository.summary))
        runCurrent()
        repository.completeDownload()
        advanceUntilIdle()

        viewModel.onAction(MailAction.MarkUnread(repository.summary))
        advanceUntilIdle()

        assertEquals(repository.summary.id to false, repository.lastSeenChange)
        assertTrue(checkNotNull(viewModel.state.value.thread).selectedSummary.isUnread)

        viewModel.onAction(MailAction.MarkRead(repository.summary))
        advanceUntilIdle()

        assertEquals(repository.summary.id to true, repository.lastSeenChange)
        assertFalse(checkNotNull(viewModel.state.value.thread).selectedSummary.isUnread)
    }

    @Test
    fun `deep linked thread survives the default mailbox selection`() = runTest(dispatcher) {
        val repository = BlockingInlineRepository()
        val viewModel =
            MailViewModel(
                accountSessionManager = FakeMailSessionManager(repository),
                clock = Clock { NOW },
                attachmentDocumentWriter = AttachmentDocumentWriter { _, _ ->
                    AppResult.Success(Unit)
                },
                settingsRepository = MailTestSettingsRepository(),
                senderFaviconRepository = SenderFaviconRepository { null },
            )

        viewModel.onAction(MailAction.AccountChanged(ACCOUNT_ID))
        runCurrent()
        viewModel.onAction(
            MailAction.NotificationSelected(
                MailDeepLink(
                    emailId = repository.summary.id,
                    threadId = repository.summary.threadId,
                    subject = repository.summary.subject,
                ),
            ),
        )
        runCurrent()
        repository.mailboxes.value = listOf(inboxMailbox())
        repository.completeDownload()
        advanceUntilIdle()

        assertEquals(
            repository.summary.threadId,
            viewModel.state.value.thread?.selectedSummary?.threadId,
        )
        assertEquals("inbox", viewModel.state.value.selectedMailboxId)
    }

    @Test
    fun `load more requests the page after the cached emails`() = runTest(dispatcher) {
        val repository = BlockingInlineRepository()
        val viewModel =
            MailViewModel(
                accountSessionManager = FakeMailSessionManager(repository),
                clock = Clock { NOW },
                attachmentDocumentWriter = AttachmentDocumentWriter { _, _ ->
                    AppResult.Success(Unit)
                },
                settingsRepository = MailTestSettingsRepository(),
                senderFaviconRepository = SenderFaviconRepository { null },
            )
        repository.mailboxes.value = listOf(inboxMailbox())
        repository.emailPage.value =
            EmailPage(
                emails = listOf(
                    repository.summary,
                    repository.summary.copy(key = EmailKey(ACCOUNT_ID, "email-2")),
                ),
                queryState = "query-1",
                total = 5,
            )

        viewModel.onAction(MailAction.AccountChanged(ACCOUNT_ID))
        advanceUntilIdle()
        viewModel.onAction(MailAction.LoadMore)
        advanceUntilIdle()

        assertEquals(
            2 to MailRepository.DEFAULT_EMAIL_PAGE_SIZE,
            repository.refreshedPages.last(),
        )
        assertFalse(viewModel.state.value.isLoadingMore)
    }

    @Test
    fun `load more ignores repeats while the next page is loading`() = runTest(dispatcher) {
        val repository = BlockingInlineRepository()
        val viewModel =
            MailViewModel(
                accountSessionManager = FakeMailSessionManager(repository),
                clock = Clock { NOW },
                attachmentDocumentWriter = AttachmentDocumentWriter { _, _ ->
                    AppResult.Success(Unit)
                },
                settingsRepository = MailTestSettingsRepository(),
                senderFaviconRepository = SenderFaviconRepository { null },
            )
        repository.mailboxes.value = listOf(inboxMailbox())
        repository.emailPage.value =
            EmailPage(listOf(repository.summary), "query-1", total = 3)

        viewModel.onAction(MailAction.AccountChanged(ACCOUNT_ID))
        advanceUntilIdle()
        repository.refreshGate = CompletableDeferred()
        viewModel.onAction(MailAction.LoadMore)
        runCurrent()
        viewModel.onAction(MailAction.LoadMore)
        runCurrent()

        assertTrue(viewModel.state.value.isLoadingMore)
        assertEquals(1, repository.refreshedPages.count { it.first == 1 })

        checkNotNull(repository.refreshGate).complete(Unit)
        advanceUntilIdle()
        assertFalse(viewModel.state.value.isLoadingMore)
    }

    @Test
    fun `load more is a no-op once the whole query is cached`() = runTest(dispatcher) {
        val repository = BlockingInlineRepository()
        val viewModel =
            MailViewModel(
                accountSessionManager = FakeMailSessionManager(repository),
                clock = Clock { NOW },
                attachmentDocumentWriter = AttachmentDocumentWriter { _, _ ->
                    AppResult.Success(Unit)
                },
                settingsRepository = MailTestSettingsRepository(),
                senderFaviconRepository = SenderFaviconRepository { null },
            )
        repository.mailboxes.value = listOf(inboxMailbox())
        repository.emailPage.value =
            EmailPage(listOf(repository.summary), "query-1", total = 1)

        viewModel.onAction(MailAction.AccountChanged(ACCOUNT_ID))
        advanceUntilIdle()
        val calls = repository.refreshedPages.size
        viewModel.onAction(MailAction.LoadMore)
        advanceUntilIdle()

        assertEquals(calls, repository.refreshedPages.size)
    }

    private fun inboxMailbox(): Mailbox = Mailbox(
        id = "inbox",
        name = "Inbox",
        parentId = null,
        role = "inbox",
        sortOrder = 0,
        totalEmails = 1,
        unreadEmails = 1,
        totalThreads = 1,
        unreadThreads = 1,
        myRights = MailboxRights(mayReadItems = true),
        isSubscribed = true,
    )

    private companion object {
        const val ACCOUNT_ID = "account-1"
        const val NOW = 1_700_000_000_000L
    }
}

private class MailTestSettingsRepository : SettingsRepository {
    private val settings = MutableStateFlow(AppSettings())

    override fun observeGlobal(): Flow<AppSettings> = settings

    override fun observe(accountId: String): Flow<AppSettings> = settings

    override suspend fun update(transform: (AppSettings) -> AppSettings): AppResult<Unit> =
        AppResult.Success(Unit)

    override suspend fun updateAccount(
        accountId: String,
        transform: (AccountSettingsOverrides) -> AccountSettingsOverrides,
    ): AppResult<Unit> = AppResult.Success(Unit)
}

private class BlockingInlineRepository : MailRepository {
    val summary =
        EmailSummary(
            key = EmailKey(ACCOUNT_ID, "email-1"),
            threadKey = ThreadKey(ACCOUNT_ID, "thread-1"),
            mailboxIds = setOf("inbox"),
            keywords = emptySet(),
            size = 256,
            receivedAt = Instant.ofEpochMilli(1_699_999_000_000L),
            sender = EmailAddress("Alice", "alice@example.com"),
            recipients = listOf("person@example.com"),
            subject = "Status",
            preview = "The message body is ready.",
            hasAttachment = true,
        )
    val downloadStarted = CompletableDeferred<Unit>()
    var lastSeenChange: Pair<String, Boolean>? = null
    private val download = CompletableDeferred<DownloadedAttachment>()
    private val inlineAttachment =
        EmailAttachment(
            localAccountId = ACCOUNT_ID,
            blobId = "inline-1",
            type = "image/png",
            name = null,
            size = 64,
            disposition = "inline",
            contentId = "logo",
        )

    val mailboxes = MutableStateFlow<List<Mailbox>>(emptyList())
    val emailPage = MutableStateFlow(EmailPage(emptyList(), "", 0))
    val refreshedPages = mutableListOf<Pair<Int, Int>>()
    var refreshGate: CompletableDeferred<Unit>? = null

    override fun observeMailboxes(): Flow<List<Mailbox>> = mailboxes

    override suspend fun refreshMailboxes(): AppResult<Unit> = AppResult.Success(Unit)

    override fun observeEmails(mailboxId: String): Flow<EmailPage> = emailPage

    override suspend fun refreshEmails(
        mailboxId: String,
        position: Int,
        limit: Int,
    ): AppResult<Unit> {
        refreshedPages += position to limit
        refreshGate?.await()
        return AppResult.Success(Unit)
    }

    override fun observePendingMutationCount(): Flow<Int> = MutableStateFlow(0)

    override fun observeIsOnline(): Flow<Boolean> = MutableStateFlow(true)

    override suspend fun setSeen(email: EmailKey, seen: Boolean): AppResult<MailMutationResult> {
        lastSeenChange = email.id to seen
        return mutationResult()
    }

    override suspend fun setFlagged(
        email: EmailKey,
        flagged: Boolean,
    ): AppResult<MailMutationResult> = mutationResult()

    override suspend fun moveEmail(
        email: EmailKey,
        targetMailboxIds: Set<String>,
    ): AppResult<MailMutationResult> = mutationResult()

    override suspend fun moveToJunk(email: EmailKey): AppResult<MailMutationResult> =
        mutationResult()

    override suspend fun destroyEmail(email: EmailKey): AppResult<MailMutationResult> =
        mutationResult()

    override suspend fun undoLastMove(): AppResult<MailMutationResult> = mutationResult()

    override suspend fun flushPendingMutations(): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun emailBody(email: EmailKey): AppResult<EmailBody> = AppResult.Success(
        EmailBody(
            summary = summary,
            sentAt = summary.receivedAt,
            from = listOf(checkNotNull(summary.sender)),
            to = listOf(EmailAddress("Person", "person@example.com")),
            cc = emptyList(),
            bcc = emptyList(),
            replyTo = emptyList(),
            sanitizedHtml = "<p>The message body is ready.</p>",
            plainText = "The message body is ready.",
            attachments = listOf(inlineAttachment),
            rawBlobId = "raw-1",
        ),
    )

    override suspend fun thread(thread: ThreadKey): AppResult<EmailThread> =
        AppResult.Success(EmailThread(thread.id, listOf(summary.id)))

    override suspend fun downloadAttachment(
        attachment: EmailAttachment,
    ): AppResult<DownloadedAttachment> {
        downloadStarted.complete(Unit)
        return AppResult.Success(download.await())
    }

    fun completeDownload() {
        download.complete(
            DownloadedAttachment(
                name = "logo.png",
                type = "image/png",
                bytes = byteArrayOf(1),
            ),
        )
    }

    private fun mutationResult(): AppResult<MailMutationResult> =
        AppResult.Success(MailMutationResult(queued = false))
}

private class FakeMailSessionManager(private val repository: MailRepository) :
    AccountSessionManager {
    override val sessions: StateFlow<Map<String, AccountSessionState>> =
        MutableStateFlow(emptyMap())

    override suspend fun connect(credentials: AccountCredentials): AppResult<AccountSummary> =
        error("Not used")

    override suspend fun restore(): AppResult<Unit> = error("Not used")

    override suspend fun remove(accountId: String): AppResult<Unit> = error("Not used")

    override fun mailRepository(accountId: String): MailRepository = repository

    override suspend fun sync(accountId: String): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun syncConnected(): Map<String, AppResult<Unit>> = emptyMap()

    override suspend fun flushPendingMutations(): Map<String, AppResult<Unit>> = emptyMap()

    override suspend fun registerPushAccounts(
        fcmToken: String,
        relayBaseUrl: String,
    ): List<AppResult<Unit>> = emptyList()

    override suspend fun renewPushAccounts(): List<AppResult<Unit>> = emptyList()

    override suspend fun accountIdForPush(deviceClientId: String): AppResult<String?> =
        AppResult.Success(null)

    override suspend fun fetchNewMailNotifications(
        accountId: String,
    ): AppResult<List<EmailSummary>> = AppResult.Success(emptyList())

    override fun closeAll() = Unit
}
