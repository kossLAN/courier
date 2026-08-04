package dev.kosslan.mail.feature.mail

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.auth.AccountCredentials
import dev.kosslan.mail.core.data.mail.DownloadedAttachment
import dev.kosslan.mail.core.data.mail.MailMutationResult
import dev.kosslan.mail.core.data.mail.MailRepository
import dev.kosslan.mail.core.data.session.AccountSessionManager
import dev.kosslan.mail.core.data.session.AccountSessionState
import dev.kosslan.mail.core.data.session.AccountSessionStatus
import dev.kosslan.mail.core.model.AccountSummary
import dev.kosslan.mail.core.model.EmailAttachment
import dev.kosslan.mail.core.model.EmailBody
import dev.kosslan.mail.core.model.EmailKey
import dev.kosslan.mail.core.model.EmailPage
import dev.kosslan.mail.core.model.EmailSummary
import dev.kosslan.mail.core.model.EmailThread
import dev.kosslan.mail.core.model.Mailbox
import dev.kosslan.mail.core.model.MailboxRights
import dev.kosslan.mail.core.model.ThreadKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MailboxDirectoryViewModelTest {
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
    fun `each account's tree appears as soon as it emits`() = runTest(dispatcher) {
        val manager = FakeDirectorySessionManager()
        val fast = manager.connect("fast")
        manager.connect("slow")
        val viewModel = MailboxDirectoryViewModel(manager)
        val collector = launch { viewModel.state.collect {} }
        advanceUntilIdle()

        fast.mailboxes.tryEmit(listOf(mailbox("fast-inbox", "Inbox")))
        advanceUntilIdle()

        // The fast account is listed even though the slow one never emitted.
        assertEquals(
            listOf("fast-inbox"),
            viewModel.state.value.accountMailboxes
                .getValue("fast")
                .map(Mailbox::id),
        )
        collector.cancel()
    }

    @Test
    fun `status-only session changes keep the mailbox observations alive`() = runTest(dispatcher) {
        val manager = FakeDirectorySessionManager()
        val repository = manager.connect("acc-1")
        val viewModel = MailboxDirectoryViewModel(manager)
        val collector = launch { viewModel.state.collect {} }
        advanceUntilIdle()
        val subscriptions = repository.subscriptions

        manager.setError("acc-1")
        advanceUntilIdle()

        assertEquals(subscriptions, repository.subscriptions)
        collector.cancel()
    }

    @Test
    fun `accounts without a ready mail repository are skipped until they connect`() =
        runTest(dispatcher) {
            val manager = FakeDirectorySessionManager()
            manager.registerConnecting("late")
            val viewModel = MailboxDirectoryViewModel(manager)
            val collector = launch { viewModel.state.collect {} }
            advanceUntilIdle()

            assertEquals(emptyMap<String, List<Mailbox>>(), viewModel.state.value.accountMailboxes)

            val repository = manager.connect("late")
            repository.mailboxes.tryEmit(listOf(mailbox("late-inbox", "Inbox")))
            advanceUntilIdle()

            assertEquals(
                listOf("late-inbox"),
                viewModel.state.value.accountMailboxes
                    .getValue("late")
                    .map(Mailbox::id),
            )
            collector.cancel()
        }
}

private fun mailbox(id: String, name: String): Mailbox = Mailbox(
    id = id,
    name = name,
    parentId = null,
    role = "inbox",
    sortOrder = 0,
    totalEmails = 0,
    unreadEmails = 0,
    totalThreads = 0,
    unreadThreads = 0,
    myRights = MailboxRights(mayReadItems = true),
    isSubscribed = true,
)

private class FakeMailboxRepository : MailRepository {
    val mailboxes = MutableSharedFlow<List<Mailbox>>(replay = 1)
    var subscriptions = 0

    override fun observeMailboxes(): Flow<List<Mailbox>> {
        subscriptions += 1
        return mailboxes
    }

    override suspend fun refreshMailboxes(): AppResult<Unit> = error("Not used")

    override fun observeEmails(mailboxId: String): Flow<EmailPage> = error("Not used")

    override suspend fun refreshEmails(
        mailboxId: String,
        position: Int,
        limit: Int,
    ): AppResult<Unit> = error("Not used")

    override fun observePendingMutationCount(): Flow<Int> = error("Not used")

    override fun observeIsOnline(): Flow<Boolean> = error("Not used")

    override suspend fun setSeen(email: EmailKey, seen: Boolean): AppResult<MailMutationResult> =
        error("Not used")

    override suspend fun setFlagged(
        email: EmailKey,
        flagged: Boolean,
    ): AppResult<MailMutationResult> = error("Not used")

    override suspend fun moveEmail(
        email: EmailKey,
        targetMailboxIds: Set<String>,
    ): AppResult<MailMutationResult> = error("Not used")

    override suspend fun moveToJunk(email: EmailKey): AppResult<MailMutationResult> =
        error("Not used")

    override suspend fun destroyEmail(email: EmailKey): AppResult<MailMutationResult> =
        error("Not used")

    override suspend fun undoLastMove(): AppResult<MailMutationResult> = error("Not used")

    override suspend fun flushPendingMutations(): AppResult<Unit> = error("Not used")

    override suspend fun emailBody(email: EmailKey): AppResult<EmailBody> = error("Not used")

    override suspend fun thread(thread: ThreadKey): AppResult<EmailThread> = error("Not used")

    override suspend fun downloadAttachment(
        attachment: EmailAttachment,
    ): AppResult<DownloadedAttachment> = error("Not used")
}

private class FakeDirectorySessionManager : AccountSessionManager {
    private val mutableSessions = MutableStateFlow<Map<String, AccountSessionState>>(emptyMap())
    private val repositories = mutableMapOf<String, FakeMailboxRepository>()

    override val sessions: StateFlow<Map<String, AccountSessionState>> = mutableSessions

    fun connect(accountId: String): FakeMailboxRepository {
        val repository = FakeMailboxRepository()
        repositories[accountId] = repository
        mutableSessions.value = mutableSessions.value +
            (accountId to state(accountId, AccountSessionStatus.CONNECTED))
        return repository
    }

    fun registerConnecting(accountId: String) {
        mutableSessions.value = mutableSessions.value +
            (accountId to state(accountId, AccountSessionStatus.CONNECTING))
    }

    fun setError(accountId: String) {
        mutableSessions.value = mutableSessions.value +
            (accountId to state(accountId, AccountSessionStatus.ERROR))
    }

    override fun mailRepository(accountId: String): MailRepository? = repositories[accountId]

    override suspend fun connect(credentials: AccountCredentials): AppResult<AccountSummary> =
        error("Not used")

    override suspend fun restore(): AppResult<Unit> = error("Not used")

    override suspend fun remove(accountId: String): AppResult<Unit> = error("Not used")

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

    private fun state(accountId: String, status: AccountSessionStatus): AccountSessionState =
        AccountSessionState(accountId = accountId, status = status)
}
