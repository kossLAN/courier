package dev.kosslan.mail.feature.auth

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.auth.AccountAuthentication
import dev.kosslan.mail.core.data.auth.AccountCredentials
import dev.kosslan.mail.core.data.auth.HandoffStateGenerator
import dev.kosslan.mail.core.data.auth.OAuthCredentialBundle
import dev.kosslan.mail.core.data.auth.PairingService
import dev.kosslan.mail.core.data.auth.QrLoginParser
import dev.kosslan.mail.core.data.auth.QrLoginPayload
import dev.kosslan.mail.core.data.auth.WebmailHandoffProtocol
import dev.kosslan.mail.core.data.auth.WebmailHandoffResult
import dev.kosslan.mail.core.data.session.AccountSessionManager
import dev.kosslan.mail.core.model.AccountSummary
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class AuthUiState(
    val serverUrl: String = "",
    val username: String = "",
    val password: String = "",
    val isPasswordVisible: Boolean = false,
    val clientCertificateAlias: String? = null,
    val isLoading: Boolean = false,
    val error: AuthError? = null,
    val connectedAccount: AccountSummary? = null,
)

internal enum class AuthError {
    REQUIRED_FIELDS,
    INVALID_SERVER,
    INVALID_QR,
    HANDOFF_FAILED,
    PAIRING_FAILED,
    AUTHENTICATION,
    NETWORK,
    RATE_LIMITED,
    ACCOUNT_LIMIT,
    SERVER,
    STORAGE,
}

internal sealed interface AuthAction {
    data class ServerUrlChanged(val value: String) : AuthAction

    data class UsernameChanged(val value: String) : AuthAction

    data class PasswordChanged(val value: String) : AuthAction

    data object TogglePasswordVisibility : AuthAction

    data object ChooseClientCertificate : AuthAction

    data class ClientCertificateSelected(val alias: String?) : AuthAction

    data object SignInWithPassword : AuthAction

    data object SignInWithWebmail : AuthAction

    data object ScanQrCode : AuthAction

    data class QrScanned(val rawValue: String) : AuthAction

    data class WebmailCallback(val callbackUrl: String) : AuthAction

    data object DismissError : AuthAction
}

internal sealed interface AuthEffect {
    data class OpenWebmail(val url: String) : AuthEffect

    data object ScanQrCode : AuthEffect

    data class ChooseClientCertificate(val currentAlias: String?) : AuthEffect
}

@HiltViewModel
public class AuthViewModel @Inject internal constructor(
    private val savedStateHandle: SavedStateHandle,
    private val accountSessionManager: AccountSessionManager,
    private val pairingService: PairingService,
    private val handoffProtocol: WebmailHandoffProtocol,
    private val stateGenerator: HandoffStateGenerator,
) : ViewModel() {
    private val mutableState = MutableStateFlow(AuthUiState())
    private val effectChannel = Channel<AuthEffect>(Channel.BUFFERED)

    internal val state: StateFlow<AuthUiState> = mutableState.asStateFlow()
    internal val effects: Flow<AuthEffect> = effectChannel.receiveAsFlow()

    internal fun onAction(action: AuthAction) {
        when (action) {
            is AuthAction.ServerUrlChanged ->
                mutableState.update {
                    it.copy(
                        serverUrl = action.value,
                        error = null,
                        connectedAccount = null,
                    )
                }

            is AuthAction.UsernameChanged ->
                mutableState.update {
                    it.copy(
                        username = action.value,
                        error = null,
                        connectedAccount = null,
                    )
                }

            is AuthAction.PasswordChanged ->
                mutableState.update {
                    it.copy(
                        password = action.value,
                        error = null,
                        connectedAccount = null,
                    )
                }

            AuthAction.TogglePasswordVisibility ->
                mutableState.update {
                    it.copy(isPasswordVisible = !it.isPasswordVisible)
                }

            AuthAction.ChooseClientCertificate ->
                effectChannel.trySend(
                    AuthEffect.ChooseClientCertificate(state.value.clientCertificateAlias),
                )

            is AuthAction.ClientCertificateSelected ->
                mutableState.update {
                    it.copy(clientCertificateAlias = action.alias, error = null)
                }

            AuthAction.SignInWithPassword -> signInWithPassword()

            AuthAction.SignInWithWebmail -> beginWebmailHandoff(state.value.serverUrl)

            AuthAction.ScanQrCode -> effectChannel.trySend(AuthEffect.ScanQrCode)

            is AuthAction.QrScanned -> handleQrCode(action.rawValue)

            is AuthAction.WebmailCallback -> handleWebmailCallback(action.callbackUrl)

            AuthAction.DismissError -> mutableState.update { it.copy(error = null) }
        }
    }

    private fun signInWithPassword() {
        val snapshot = state.value
        if (
            snapshot.serverUrl.isBlank() ||
            snapshot.username.isBlank() ||
            snapshot.password.isBlank()
        ) {
            mutableState.update { it.copy(error = AuthError.REQUIRED_FIELDS) }
        } else {
            connect(
                AccountCredentials.create(
                    serverUrl = snapshot.serverUrl,
                    username = snapshot.username,
                    authentication = AccountAuthentication.Password(snapshot.password),
                    clientCertificateAlias = snapshot.clientCertificateAlias,
                ),
            )
        }
    }

    private fun beginWebmailHandoff(webmailUrl: String) {
        val handoffState = stateGenerator.create()
        val loginUrl =
            try {
                handoffProtocol.buildLoginUrl(webmailUrl, handoffState)
            } catch (_: IllegalArgumentException) {
                null
            }
        if (loginUrl == null) {
            mutableState.update { it.copy(error = AuthError.INVALID_SERVER) }
        } else {
            savedStateHandle[EXPECTED_HANDOFF_STATE] = handoffState
            mutableState.update { it.copy(serverUrl = webmailUrl, error = null) }
            effectChannel.trySend(AuthEffect.OpenWebmail(loginUrl))
        }
    }

    private fun handleQrCode(rawValue: String) {
        when (val payload = QrLoginParser.parse(rawValue)) {
            is QrLoginPayload.Connect -> beginWebmailHandoff(payload.webmailUrl)
            is QrLoginPayload.Pair -> redeemPairingCode(payload)
            null -> mutableState.update { it.copy(error = AuthError.INVALID_QR) }
        }
    }

    private fun redeemPairingCode(payload: QrLoginPayload.Pair) {
        mutableState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            when (
                val result =
                    pairingService.redeem(
                        webmailUrl = payload.webmailUrl,
                        code = payload.code,
                        clientCertificateAlias = state.value.clientCertificateAlias,
                    )
            ) {
                is AppResult.Success ->
                    connectCredentials(
                        createOAuthCredentials(
                            serverUrl = result.value.serverUrl,
                            tokens = result.value.tokens,
                            clientCertificateAlias = state.value.clientCertificateAlias,
                        ),
                    )

                is AppResult.Failure ->
                    mutableState.update {
                        it.copy(isLoading = false, error = AuthError.PAIRING_FAILED)
                    }
            }
        }
    }

    private fun handleWebmailCallback(callbackUrl: String) {
        val expectedState = savedStateHandle.get<String>(EXPECTED_HANDOFF_STATE)
        if (expectedState == null) {
            mutableState.update { it.copy(error = AuthError.HANDOFF_FAILED) }
        } else {
            when (val result = handoffProtocol.parseCallback(callbackUrl, expectedState)) {
                is AppResult.Success -> {
                    savedStateHandle.remove<String>(EXPECTED_HANDOFF_STATE)
                    connectHandoff(result.value)
                }

                is AppResult.Failure ->
                    mutableState.update { it.copy(error = AuthError.HANDOFF_FAILED) }
            }
        }
    }

    private fun connectHandoff(result: WebmailHandoffResult) {
        val credentials =
            when (result) {
                is WebmailHandoffResult.Password ->
                    AccountCredentials.create(
                        serverUrl = result.serverUrl,
                        username = result.username,
                        authentication = AccountAuthentication.Password(result.password),
                        clientCertificateAlias = state.value.clientCertificateAlias,
                    )

                is WebmailHandoffResult.OAuth ->
                    createOAuthCredentials(
                        serverUrl = result.serverUrl,
                        tokens = result.tokens,
                        clientCertificateAlias = state.value.clientCertificateAlias,
                    )
            }
        connect(credentials)
    }

    private fun connect(credentials: AccountCredentials) {
        mutableState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            connectCredentials(credentials)
        }
    }

    private suspend fun connectCredentials(credentials: AccountCredentials) {
        when (val result = accountSessionManager.connect(credentials)) {
            is AppResult.Success ->
                mutableState.update {
                    it.copy(
                        password = "",
                        isLoading = false,
                        error = null,
                        connectedAccount = result.value,
                    )
                }

            is AppResult.Failure ->
                mutableState.update {
                    it.copy(isLoading = false, error = result.error.toAuthError())
                }
        }
    }
}

private fun createOAuthCredentials(
    serverUrl: String,
    tokens: OAuthCredentialBundle,
    clientCertificateAlias: String?,
): AccountCredentials = AccountCredentials.create(
    serverUrl = serverUrl,
    username = OAUTH_PENDING_USERNAME,
    authentication = AccountAuthentication.Bearer(tokens),
    clientCertificateAlias = clientCertificateAlias,
)

private fun AppError.toAuthError(): AuthError = when (this) {
    is AppError.Authentication -> AuthError.AUTHENTICATION
    is AppError.Network, AppError.Offline -> AuthError.NETWORK
    is AppError.RateLimited -> AuthError.RATE_LIMITED
    is AppError.Conflict -> AuthError.ACCOUNT_LIMIT
    is AppError.Storage -> AuthError.STORAGE
    is AppError.Method, is AppError.Protocol -> AuthError.SERVER
}

private const val EXPECTED_HANDOFF_STATE: String = "expected_handoff_state"
private const val OAUTH_PENDING_USERNAME: String = "oauth-pending"
