package dev.kosslan.mail

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.session.AccountSessionManager
import dev.kosslan.mail.core.data.session.AccountSessionState
import dev.kosslan.mail.core.data.session.AccountSessionStatus
import dev.kosslan.mail.core.data.settings.SettingsRepository
import dev.kosslan.mail.core.model.AccountRegistryState
import dev.kosslan.mail.core.model.AccountSettingsOverrides
import dev.kosslan.mail.core.model.AccountSummary
import dev.kosslan.mail.core.model.AppSettings
import dev.kosslan.mail.core.model.AppearanceSettings
import dev.kosslan.mail.core.model.ThemeMode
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
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `persisted active connected account drives account scoped screens`() = runTest(dispatcher) {
        val first = account("first")
        val second = account("second")
        val sessions =
            MutableStateFlow(
                mapOf(
                    first.id to connected(first.id),
                    second.id to connected(second.id),
                ),
            )
        val registry =
            MutableStateFlow(
                AccountRegistryState(
                    accounts = listOf(first, second),
                    activeAccountId = second.id,
                    defaultAccountId = first.id,
                ),
            )
        val manager = RecordingAppSessionManager(sessions, registry)
        val viewModel = AppViewModel(manager, FakeAppSettingsRepository())

        advanceUntilIdle()

        assertEquals(second.id, viewModel.state.value.connectedAccountId)
        assertEquals(listOf(first.id, second.id), viewModel.state.value.accounts.map { it.id })
    }

    @Test
    fun `select account delegates to the session manager`() = runTest(dispatcher) {
        val manager =
            RecordingAppSessionManager(
                MutableStateFlow(emptyMap()),
                MutableStateFlow(AccountRegistryState()),
            )
        val viewModel = AppViewModel(manager, FakeAppSettingsRepository())

        viewModel.selectAccount("second")
        advanceUntilIdle()

        assertEquals(listOf("second"), manager.selectedAccountIds)
    }

    @Test
    fun `global appearance settings drive the application theme`() = runTest(dispatcher) {
        val settings =
            FakeAppSettingsRepository(
                AppSettings(appearance = AppearanceSettings(theme = ThemeMode.DARK)),
            )
        val manager =
            RecordingAppSessionManager(
                MutableStateFlow(emptyMap()),
                MutableStateFlow(AccountRegistryState()),
            )
        val viewModel = AppViewModel(manager, settings)

        advanceUntilIdle()

        assertEquals(ThemeMode.DARK, viewModel.state.value.appearance.theme)
    }
}

private class FakeAppSettingsRepository(initial: AppSettings = AppSettings()) :
    SettingsRepository {
    private val settings = MutableStateFlow(initial)

    override fun observeGlobal(): Flow<AppSettings> = settings

    override fun observe(accountId: String): Flow<AppSettings> = settings

    override suspend fun update(transform: (AppSettings) -> AppSettings): AppResult<Unit> {
        settings.value = transform(settings.value)
        return AppResult.Success(Unit)
    }

    override suspend fun updateAccount(
        accountId: String,
        transform: (AccountSettingsOverrides) -> AccountSettingsOverrides,
    ): AppResult<Unit> = AppResult.Success(Unit)
}

private class RecordingAppSessionManager(
    override val sessions: StateFlow<Map<String, AccountSessionState>>,
    override val accounts: Flow<AccountRegistryState>,
) : AccountSessionManager {
    val selectedAccountIds = mutableListOf<String>()

    override suspend fun selectAccount(accountId: String): AppResult<Unit> {
        selectedAccountIds += accountId
        return AppResult.Success(Unit)
    }

    override suspend fun connect(
        credentials: dev.kosslan.mail.core.data.auth.AccountCredentials,
    ): AppResult<AccountSummary> = error("Not used")

    override suspend fun restore(): AppResult<Unit> = error("Not used")

    override suspend fun remove(accountId: String): AppResult<Unit> = error("Not used")

    override fun mailRepository(
        accountId: String,
    ): dev.kosslan.mail.core.data.mail.MailRepository? = null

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
    ): AppResult<List<dev.kosslan.mail.core.model.EmailSummary>> = AppResult.Success(emptyList())

    override fun closeAll() = Unit
}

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

private fun connected(accountId: String): AccountSessionState =
    AccountSessionState(accountId, AccountSessionStatus.CONNECTED)
