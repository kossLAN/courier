package dev.kosslan.mail.feature.mail

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.common.Clock
import dev.kosslan.mail.core.data.auth.AccountCredentials
import dev.kosslan.mail.core.data.avatar.SenderFaviconRepository
import dev.kosslan.mail.core.data.mail.MailRepository
import dev.kosslan.mail.core.data.session.AccountSessionManager
import dev.kosslan.mail.core.data.session.AccountSessionState
import dev.kosslan.mail.core.data.settings.SettingsRepository
import dev.kosslan.mail.core.model.AccountSettingsOverrides
import dev.kosslan.mail.core.model.AccountSummary
import dev.kosslan.mail.core.model.AppSettings
import dev.kosslan.mail.core.model.EmailSummary
import dev.kosslan.mail.core.model.UnifiedEmailSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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
class UnifiedInboxViewModelTest {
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
    fun `cached messages keep account attribution`() = runTest(dispatcher) {
        val manager = FakeUnifiedSessionManager()
        val attributed = previewUnifiedInboxState().emails.first()
        val viewModel =
            UnifiedInboxViewModel(
                manager,
                Clock { NOW },
                UnifiedTestSettingsRepository(),
                SenderFaviconRepository { null },
            )

        manager.emails.value = listOf(attributed)
        advanceUntilIdle()

        assertEquals(listOf(attributed), viewModel.state.value.emails)
        assertEquals(attributed.accountId, viewModel.state.value.emails.single().accountId)
    }

    @Test
    fun `unified inbox filters preserve matching account attribution`() {
        val state = previewUnifiedInboxState()

        assertEquals(
            listOf("personal"),
            state
                .copy(searchQuery = "Alice", inboxFilter = InboxFilter.ATTACHMENTS)
                .visibleEmails()
                .map { it.accountId },
        )
        assertEquals(
            listOf("work"),
            state.copy(searchQuery = "server").visibleEmails().map { it.accountId },
        )
    }

    @Test
    fun `refresh synchronizes every account and exposes a typed failure`() = runTest(dispatcher) {
        val manager =
            FakeUnifiedSessionManager(
                syncResults =
                    mapOf(
                        "personal" to AppResult.Success(Unit),
                        "work" to AppResult.Failure(AppError.Network()),
                    ),
            )
        val viewModel =
            UnifiedInboxViewModel(
                manager,
                Clock { NOW },
                UnifiedTestSettingsRepository(),
                SenderFaviconRepository { null },
            )

        viewModel.onAction(UnifiedInboxAction.Refresh)
        advanceUntilIdle()

        assertEquals(1, manager.syncCount)
        assertEquals(false, viewModel.state.value.isRefreshing)
        assertEquals(UnifiedInboxError.NETWORK, viewModel.state.value.error)
    }

    private companion object {
        const val NOW: Long = 1_700_000_000_000L
    }
}

private class UnifiedTestSettingsRepository : SettingsRepository {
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

private class FakeUnifiedSessionManager(
    private val syncResults: Map<String, AppResult<Unit>> = emptyMap(),
) : AccountSessionManager {
    override val sessions: StateFlow<Map<String, AccountSessionState>> =
        MutableStateFlow(emptyMap())
    val emails = MutableStateFlow<List<UnifiedEmailSummary>>(emptyList())
    var syncCount: Int = 0
        private set

    override fun observeUnifiedInbox(): Flow<List<UnifiedEmailSummary>> = emails

    override suspend fun connect(credentials: AccountCredentials): AppResult<AccountSummary> =
        error("Not used")

    override suspend fun restore(): AppResult<Unit> = error("Not used")

    override suspend fun remove(accountId: String): AppResult<Unit> = error("Not used")

    override fun mailRepository(accountId: String): MailRepository? = null

    override suspend fun sync(accountId: String): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun syncConnected(): Map<String, AppResult<Unit>> {
        syncCount += 1
        return syncResults
    }

    override suspend fun flushPendingMutations(): Map<String, AppResult<Unit>> = emptyMap()

    override suspend fun registerPushAccounts(
        fcmToken: String,
        relayBaseUrl: String,
    ): List<AppResult<Unit>> = emptyList()

    override suspend fun renewPushAccounts(): List<AppResult<Unit>> = emptyList()

    override suspend fun accountIdForPush(deviceClientId: String): AppResult<String?> =
        AppResult.Success(null)

    override suspend fun fetchNewMailNotification(accountId: String): AppResult<EmailSummary?> =
        AppResult.Success(null)

    override fun closeAll() = Unit
}
