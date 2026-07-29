package dev.kosslan.mail.feature.settings

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.auth.AccountCredentials
import dev.kosslan.mail.core.data.mail.MailRepository
import dev.kosslan.mail.core.data.security.AccountSecurityRepository
import dev.kosslan.mail.core.data.security.AccountSecurityState
import dev.kosslan.mail.core.data.security.CreatedSecurityCredential
import dev.kosslan.mail.core.data.security.NewSecurityCredential
import dev.kosslan.mail.core.data.security.SecurityCredentialKind
import dev.kosslan.mail.core.data.security.SecurityEncryption
import dev.kosslan.mail.core.data.session.AccountSessionManager
import dev.kosslan.mail.core.data.session.AccountSessionState
import dev.kosslan.mail.core.model.AccountSummary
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AccountSecurityViewModelTest {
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
    fun `absent Stalwart capability shows notice without making a remote call`() =
        runTest(dispatcher) {
            val viewModel = AccountSecurityViewModel(FakeSecuritySessionManager(null))

            viewModel.onAction(AccountSecurityAction.AccountChanged("account"))
            advanceUntilIdle()

            assertFalse(viewModel.state.value.isSupported)
            assertFalse(viewModel.state.value.isLoading)
        }

    @Test
    fun `password validation rejects short and mismatched replacements`() = runTest(dispatcher) {
        val repository = FakeAccountSecurityRepository()
        val viewModel = AccountSecurityViewModel(FakeSecuritySessionManager(repository))
        viewModel.onAction(AccountSecurityAction.AccountChanged("account"))
        advanceUntilIdle()

        viewModel.onAction(AccountSecurityAction.CurrentPasswordChanged("old-password"))
        viewModel.onAction(AccountSecurityAction.NewPasswordChanged("short"))
        viewModel.onAction(AccountSecurityAction.ConfirmPasswordChanged("different"))
        viewModel.onAction(AccountSecurityAction.ChangePassword)
        advanceUntilIdle()

        assertEquals(AccountSecurityError.PASSWORD_INVALID, viewModel.state.value.error)
        assertNull(repository.changedPassword)
    }

    @Test
    fun `successful password change clears secrets and reloads server state`() =
        runTest(dispatcher) {
            val repository = FakeAccountSecurityRepository()
            val viewModel = AccountSecurityViewModel(FakeSecuritySessionManager(repository))
            viewModel.onAction(AccountSecurityAction.AccountChanged("account"))
            advanceUntilIdle()

            viewModel.onAction(AccountSecurityAction.CurrentPasswordChanged("old-password"))
            viewModel.onAction(AccountSecurityAction.NewPasswordChanged("new-password"))
            viewModel.onAction(AccountSecurityAction.ConfirmPasswordChanged("new-password"))
            viewModel.onAction(AccountSecurityAction.ChangePassword)
            advanceUntilIdle()

            assertEquals("old-password" to "new-password", repository.changedPassword)
            assertEquals(2, repository.loadCalls)
            assertEquals("", viewModel.state.value.currentPassword)
            assertEquals("", viewModel.state.value.newPassword)
            assertEquals("", viewModel.state.value.confirmPassword)
        }

    @Test
    fun `credential creation exposes the one-time secret and reloads lists`() =
        runTest(dispatcher) {
            val repository = FakeAccountSecurityRepository()
            val viewModel = AccountSecurityViewModel(FakeSecuritySessionManager(repository))
            viewModel.onAction(AccountSecurityAction.AccountChanged("account"))
            advanceUntilIdle()
            viewModel.onAction(AccountSecurityAction.CredentialDescriptionChanged("Laptop"))
            viewModel.onAction(
                AccountSecurityAction.CredentialExpiresAtChanged("2027-01-01T00:00:00Z"),
            )
            viewModel.onAction(
                AccountSecurityAction.CredentialAllowedIpsChanged("192.0.2.4, 2001:db8::1"),
            )

            viewModel.onAction(
                AccountSecurityAction.CreateCredential(SecurityCredentialKind.API_KEY),
            )
            advanceUntilIdle()

            assertEquals(SecurityCredentialKind.API_KEY, repository.createdKind)
            assertEquals("Laptop", repository.createdInput?.description)
            assertEquals(
                listOf("192.0.2.4", "2001:db8::1"),
                repository.createdInput?.allowedIps,
            )
            assertEquals("one-time-secret", viewModel.state.value.createdCredential?.secret)
            assertEquals(2, repository.loadCalls)
        }

    @Test
    fun `starting TOTP enrollment creates an authenticator URI for the account`() =
        runTest(dispatcher) {
            val repository = FakeAccountSecurityRepository()
            val viewModel = AccountSecurityViewModel(FakeSecuritySessionManager(repository))
            viewModel.onAction(AccountSecurityAction.AccountChanged("account"))
            advanceUntilIdle()

            viewModel.onAction(AccountSecurityAction.StartTotpEnrollment)

            assertTrue(viewModel.state.value.totpEnrollment?.url?.startsWith("otpauth://") == true)
            assertTrue(
                viewModel.state.value.totpEnrollment?.url?.contains("ada%40example.com") == true,
            )
        }
}

private class FakeAccountSecurityRepository : AccountSecurityRepository {
    override val isSupported = true
    override val isPasswordAuthentication = true
    override val username = "ada@example.com"
    var loadCalls = 0
    var changedPassword: Pair<String, String>? = null
    var createdKind: SecurityCredentialKind? = null
    var createdInput: NewSecurityCredential? = null

    override suspend fun load(): AppResult<AccountSecurityState> {
        loadCalls++
        return AppResult.Success(
            AccountSecurityState(
                totpEnabled = false,
                appPasswords = emptyList(),
                apiKeys = emptyList(),
                displayName = "Ada",
                encryption = SecurityEncryption.AES_256,
            ),
        )
    }

    override suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
    ): AppResult<Unit> {
        changedPassword = currentPassword to newPassword
        return AppResult.Success(Unit)
    }

    override suspend fun updateDisplayName(displayName: String): AppResult<Unit> =
        AppResult.Success(Unit)

    override suspend fun enableTotp(
        currentPassword: String,
        otpUrl: String,
        code: String,
    ): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun disableTotp(currentPassword: String): AppResult<Unit> =
        AppResult.Success(Unit)

    override suspend fun createCredential(
        kind: SecurityCredentialKind,
        input: NewSecurityCredential,
    ): AppResult<CreatedSecurityCredential> {
        createdKind = kind
        createdInput = input
        return AppResult.Success(CreatedSecurityCredential("created", "one-time-secret"))
    }

    override suspend fun removeCredential(
        kind: SecurityCredentialKind,
        credentialId: String,
    ): AppResult<Unit> = AppResult.Success(Unit)
}

private class FakeSecuritySessionManager(private val repository: AccountSecurityRepository?) :
    AccountSessionManager {
    override val sessions: StateFlow<Map<String, AccountSessionState>> =
        MutableStateFlow(emptyMap())

    override suspend fun connect(credentials: AccountCredentials): AppResult<AccountSummary> =
        AppResult.Failure(AppError.Authentication())

    override suspend fun restore(): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun remove(accountId: String): AppResult<Unit> = AppResult.Success(Unit)

    override fun mailRepository(accountId: String): MailRepository? = null

    override fun accountSecurityRepository(accountId: String): AccountSecurityRepository? =
        repository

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
