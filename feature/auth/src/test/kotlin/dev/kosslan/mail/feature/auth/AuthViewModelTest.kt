package dev.kosslan.mail.feature.auth

import androidx.lifecycle.SavedStateHandle
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.auth.AccountAuthentication
import dev.kosslan.mail.core.data.auth.AccountCredentials
import dev.kosslan.mail.core.data.auth.HandoffStateGenerator
import dev.kosslan.mail.core.data.auth.OAuthCredentialBundle
import dev.kosslan.mail.core.data.auth.PairingResult
import dev.kosslan.mail.core.data.auth.PairingService
import dev.kosslan.mail.core.data.auth.WebmailHandoffProtocol
import dev.kosslan.mail.core.data.session.AccountSessionManager
import dev.kosslan.mail.core.data.session.AccountSessionState
import dev.kosslan.mail.core.model.AccountSummary
import dev.kosslan.mail.core.model.EmailSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var sessionManager: RecordingAccountSessionManager
    private lateinit var pairingService: RecordingPairingService
    private lateinit var viewModel: AuthViewModel

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        sessionManager = RecordingAccountSessionManager()
        pairingService = RecordingPairingService()
        viewModel =
            AuthViewModel(
                savedStateHandle = SavedStateHandle(),
                accountSessionManager = sessionManager,
                pairingService = pairingService,
                handoffProtocol = WebmailHandoffProtocol(),
                stateGenerator = HandoffStateGenerator { SINGLE_USE_STATE },
            )
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `password sign in connects with selected client certificate`() = runTest(dispatcher) {
        viewModel.onAction(AuthAction.ServerUrlChanged(SERVER_URL))
        viewModel.onAction(AuthAction.UsernameChanged(USERNAME))
        viewModel.onAction(AuthAction.PasswordChanged(PASSWORD))
        viewModel.onAction(AuthAction.ClientCertificateSelected(CERTIFICATE_ALIAS))

        viewModel.onAction(AuthAction.SignInWithPassword)
        advanceUntilIdle()

        val credentials = sessionManager.connectedCredentials.single()
        assertEquals(CERTIFICATE_ALIAS, credentials.clientCertificateAlias)
        val password =
            assertInstanceOf(
                AccountAuthentication.Password::class.java,
                credentials.authentication,
            )
        assertEquals(PASSWORD, password.password)
        assertEquals(USERNAME, viewModel.state.value.connectedAccount?.email)
        assertNull(viewModel.state.value.error)
    }

    @Test
    fun `webmail OAuth callback is single-use and connects bearer credentials`() =
        runTest(dispatcher) {
            viewModel.onAction(AuthAction.ServerUrlChanged(WEBMAIL_URL))
            val effect = async { viewModel.effects.first() }

            viewModel.onAction(AuthAction.SignInWithWebmail)
            runCurrent()

            val openWebmail = assertInstanceOf(AuthEffect.OpenWebmail::class.java, effect.await())
            assertEquals(
                "$WEBMAIL_URL/login" +
                    "?mobile_redirect_uri=couriermobile%3A%2F%2Fauth%2Fcallback" +
                    "&mobile_state=$SINGLE_USE_STATE",
                openWebmail.url,
            )

            viewModel.onAction(AuthAction.WebmailCallback(OAUTH_CALLBACK))
            advanceUntilIdle()

            val credentials = sessionManager.connectedCredentials.single()
            assertInstanceOf(AccountAuthentication.Bearer::class.java, credentials.authentication)
            assertEquals(OAUTH_PENDING_USERNAME, credentials.username)
            assertEquals(USERNAME, viewModel.state.value.connectedAccount?.email)

            viewModel.onAction(AuthAction.WebmailCallback(OAUTH_CALLBACK))
            assertEquals(AuthError.HANDOFF_FAILED, viewModel.state.value.error)
        }

    @Test
    fun `forged callback cannot consume the pending webmail handoff`() = runTest(dispatcher) {
        viewModel.onAction(AuthAction.ServerUrlChanged(WEBMAIL_URL))
        viewModel.onAction(AuthAction.SignInWithWebmail)
        runCurrent()

        viewModel.onAction(
            AuthAction.WebmailCallback(
                "couriermobile://auth/callback#state=forged&flow=oauth",
            ),
        )
        viewModel.onAction(AuthAction.WebmailCallback(OAUTH_CALLBACK))
        advanceUntilIdle()

        assertEquals(1, sessionManager.connectedCredentials.size)
        assertNull(viewModel.state.value.error)
    }

    @Test
    fun `pairing QR redeems one-time code and connects OAuth account`() = runTest(dispatcher) {
        pairingService.result =
            AppResult.Success(
                PairingResult(
                    serverUrl = SERVER_URL,
                    tokens =
                        OAuthCredentialBundle(
                            accessToken = ACCESS_TOKEN,
                            tokenEndpoint = TOKEN_ENDPOINT,
                            clientId = CLIENT_ID,
                        ),
                ),
            )
        viewModel.onAction(AuthAction.ClientCertificateSelected(CERTIFICATE_ALIAS))

        viewModel.onAction(
            AuthAction.QrScanned(
                "couriermail://pair?server=https%3A%2F%2Fwebmail.example.com&code=one-time",
            ),
        )
        advanceUntilIdle()

        assertEquals(
            Triple(WEBMAIL_URL, "one-time", CERTIFICATE_ALIAS),
            pairingService.redemptions.single(),
        )
        val credentials = sessionManager.connectedCredentials.single()
        assertInstanceOf(AccountAuthentication.Bearer::class.java, credentials.authentication)
        assertEquals(USERNAME, viewModel.state.value.connectedAccount?.email)
    }

    @Test
    fun `invalid QR shows a stable UI error without connecting`() {
        viewModel.onAction(AuthAction.QrScanned("not a login QR"))

        assertEquals(AuthError.INVALID_QR, viewModel.state.value.error)
        assertEquals(emptyList<AccountCredentials>(), sessionManager.connectedCredentials)
    }

    private companion object {
        const val SERVER_URL: String = "https://mail.example.com"
        const val WEBMAIL_URL: String = "https://webmail.example.com"
        const val USERNAME: String = "person@example.com"
        const val PASSWORD: String = "secret"
        const val CERTIFICATE_ALIAS: String = "work-cert"
        const val SINGLE_USE_STATE: String = "single-use-state"
        const val ACCESS_TOKEN: String = "access"
        const val TOKEN_ENDPOINT: String = "https://auth.example.com/token"
        const val CLIENT_ID: String = "android-mail"
        const val OAUTH_PENDING_USERNAME: String = "oauth-pending"
        const val OAUTH_CALLBACK: String =
            "couriermobile://auth/callback" +
                "#state=single-use-state&flow=oauth" +
                "&server_url=https%3A%2F%2Fmail.example.com" +
                "&access_token=access" +
                "&token_endpoint=https%3A%2F%2Fauth.example.com%2Ftoken" +
                "&client_id=android-mail"
    }
}

private class RecordingAccountSessionManager : AccountSessionManager {
    override val sessions: StateFlow<Map<String, AccountSessionState>> =
        MutableStateFlow(emptyMap())

    val connectedCredentials = mutableListOf<AccountCredentials>()

    override suspend fun connect(credentials: AccountCredentials): AppResult<AccountSummary> {
        connectedCredentials += credentials
        return AppResult.Success(
            AccountSummary(
                id = credentials.accountId,
                serverUrl = credentials.serverUrl,
                username = USERNAME,
                displayName = USERNAME,
                email = USERNAME,
                lastLoginAtEpochMillis = 0L,
                isConnected = true,
                hasError = false,
            ),
        )
    }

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
    ): AppResult<List<EmailSummary>> = AppResult.Success(emptyList())

    override fun closeAll() = Unit

    private companion object {
        const val USERNAME: String = "person@example.com"
    }
}

private class RecordingPairingService : PairingService {
    var result: AppResult<PairingResult> = errorResult()
    val redemptions = mutableListOf<Triple<String, String, String?>>()

    override suspend fun redeem(
        webmailUrl: String,
        code: String,
        clientCertificateAlias: String?,
    ): AppResult<PairingResult> {
        redemptions += Triple(webmailUrl, code, clientCertificateAlias)
        return result
    }

    private companion object {
        fun errorResult(): AppResult<PairingResult> =
            AppResult.Failure(dev.kosslan.mail.core.common.AppError.Authentication())
    }
}
