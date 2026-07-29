package dev.kosslan.mail.feature.settings

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.auth.AccountCredentials
import dev.kosslan.mail.core.data.filter.FilterRepository
import dev.kosslan.mail.core.data.filter.FilterRule
import dev.kosslan.mail.core.data.filter.FilterSaveRequest
import dev.kosslan.mail.core.data.filter.FilterSaveResult
import dev.kosslan.mail.core.data.filter.FilterSnapshot
import dev.kosslan.mail.core.data.filter.FilterValidation
import dev.kosslan.mail.core.data.filter.VacationSettings
import dev.kosslan.mail.core.data.mail.MailRepository
import dev.kosslan.mail.core.data.session.AccountSessionManager
import dev.kosslan.mail.core.data.session.AccountSessionState
import dev.kosslan.mail.core.data.session.AccountSessionStatus
import dev.kosslan.mail.core.model.AccountSummary
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FilterSettingsViewModelTest {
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
    fun `account change loads filters and vacation from the active repository`() =
        runTest(dispatcher) {
            val repository = FakeFilterRepository()
            repository.snapshot =
                FilterSnapshot(
                    capabilities = null,
                    activeScriptId = "script-1",
                    rules = listOf(FilterRule("rule-1", "Project")),
                    isOpaque = false,
                    rawScript = "keep;",
                    externalRequires = emptyList(),
                )
            repository.vacation = VacationSettings(isEnabled = true, subject = "Away")
            val viewModel = FilterSettingsViewModel(FakeFilterSessionManager(repository))

            viewModel.onAction(FilterSettingsAction.AccountChanged("account-1"))
            advanceUntilIdle()

            assertEquals("script-1", viewModel.state.value.activeScriptId)
            assertEquals("Project", viewModel.state.value.rules.single().name)
            assertEquals("Away", viewModel.state.value.vacation.subject)
            assertFalse(viewModel.state.value.isLoading)
        }

    @Test
    fun `returning to the same account refreshes server state`() = runTest(dispatcher) {
        val repository = FakeFilterRepository()
        val viewModel = FilterSettingsViewModel(FakeFilterSessionManager(repository))

        viewModel.onAction(FilterSettingsAction.AccountChanged("account"))
        advanceUntilIdle()
        repository.snapshot = repository.snapshot.copy(rawScript = "updated")
        viewModel.onAction(FilterSettingsAction.AccountChanged("account"))
        advanceUntilIdle()

        assertEquals("updated", viewModel.state.value.rawScript)
        assertEquals(2, repository.loadCalls)
    }

    @Test
    fun `external rules cannot be changed deleted or reordered`() = runTest(dispatcher) {
        val external =
            FilterRule(
                id = "external",
                name = "Roundcube",
                origin = dev.kosslan.mail.core.data.filter.FilterOrigin.EXTERNAL,
            )
        val managed = FilterRule(id = "managed", name = "Mine")
        val repository = FakeFilterRepository()
        repository.snapshot =
            FilterSnapshot(
                capabilities = null,
                activeScriptId = "script",
                rules = listOf(managed, external),
                isOpaque = false,
                rawScript = "",
                externalRequires = emptyList(),
            )
        val viewModel = FilterSettingsViewModel(FakeFilterSessionManager(repository))
        viewModel.onAction(FilterSettingsAction.AccountChanged("account"))
        advanceUntilIdle()

        viewModel.onAction(
            FilterSettingsAction.UpdateRule(external.copy(name = "Changed")),
        )
        viewModel.onAction(FilterSettingsAction.DeleteRule("external"))
        viewModel.onAction(FilterSettingsAction.MoveRule("external", -1))

        assertEquals(listOf("Mine", "Roundcube"), viewModel.state.value.rules.map { it.name })
    }

    @Test
    fun `invalid raw script is not saved`() = runTest(dispatcher) {
        val repository = FakeFilterRepository()
        repository.validation = FilterValidation(false, listOf("line 1"))
        val viewModel = FilterSettingsViewModel(FakeFilterSessionManager(repository))
        viewModel.onAction(FilterSettingsAction.AccountChanged("account"))
        advanceUntilIdle()
        viewModel.onAction(FilterSettingsAction.EditorChanged(true))
        viewModel.onAction(FilterSettingsAction.RawScriptChanged("bad"))

        viewModel.onAction(FilterSettingsAction.SaveFilters)
        advanceUntilIdle()

        assertEquals(0, repository.saveCalls)
        assertEquals(listOf("line 1"), viewModel.state.value.validation?.errors)
        assertFalse(viewModel.state.value.isSaving)
    }

    @Test
    fun `valid raw script saves unchanged and vacation saves separately`() = runTest(dispatcher) {
        val repository = FakeFilterRepository()
        val viewModel = FilterSettingsViewModel(FakeFilterSessionManager(repository))
        viewModel.onAction(FilterSettingsAction.AccountChanged("account"))
        advanceUntilIdle()
        viewModel.onAction(FilterSettingsAction.EditorChanged(true))
        viewModel.onAction(FilterSettingsAction.RawScriptChanged("keep;\r\n"))

        viewModel.onAction(FilterSettingsAction.SaveFilters)
        viewModel.onAction(
            FilterSettingsAction.VacationChanged(
                VacationSettings(isEnabled = true, textBody = "Away"),
            ),
        )
        viewModel.onAction(FilterSettingsAction.SaveVacation)
        advanceUntilIdle()

        assertEquals("keep;\r\n", repository.savedRequest?.rawScript)
        assertTrue(repository.savedRequest?.useRawEditor == true)
        assertEquals("Away", repository.savedVacation?.textBody)
    }
}

private class FakeFilterRepository : FilterRepository {
    override val isSupported = true
    override val isVacationSupported = true
    var snapshot =
        FilterSnapshot(
            capabilities = null,
            activeScriptId = null,
            rules = emptyList(),
            isOpaque = false,
            rawScript = "",
            externalRequires = emptyList(),
        )
    var vacation = VacationSettings()
    var validation = FilterValidation(true)
    var loadCalls = 0
    var saveCalls = 0
    var savedRequest: FilterSaveRequest? = null
    var savedVacation: VacationSettings? = null

    override suspend fun loadFilters(): AppResult<FilterSnapshot> {
        loadCalls++
        return AppResult.Success(snapshot)
    }

    override suspend fun saveFilters(request: FilterSaveRequest): AppResult<FilterSaveResult> {
        saveCalls++
        savedRequest = request
        return AppResult.Success(
            FilterSaveResult(
                request.activeScriptId ?: UUID.randomUUID().toString(),
                request.rawScript,
            ),
        )
    }

    override suspend fun validateScript(content: String): AppResult<FilterValidation> =
        AppResult.Success(validation)

    override suspend fun loadVacation(): AppResult<VacationSettings> = AppResult.Success(vacation)

    override suspend fun saveVacation(settings: VacationSettings): AppResult<Unit> {
        savedVacation = settings
        return AppResult.Success(Unit)
    }
}

private class FakeFilterSessionManager(private val repository: FilterRepository) :
    AccountSessionManager {
    override val sessions: StateFlow<Map<String, AccountSessionState>> =
        MutableStateFlow(
            mapOf(
                "account" to
                    AccountSessionState("account", AccountSessionStatus.CONNECTED),
            ),
        )

    override suspend fun connect(credentials: AccountCredentials): AppResult<AccountSummary> =
        AppResult.Failure(AppError.Authentication())

    override suspend fun restore(): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun remove(accountId: String): AppResult<Unit> = AppResult.Success(Unit)

    override fun mailRepository(accountId: String): MailRepository? = null

    override fun filterRepository(accountId: String): FilterRepository = repository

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
