package dev.kosslan.mail.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.common.generateTotpEnrollment
import dev.kosslan.mail.core.data.security.AccountSecurityRepository
import dev.kosslan.mail.core.data.security.NewSecurityCredential
import dev.kosslan.mail.core.data.security.SecurityCredentialKind
import dev.kosslan.mail.core.data.session.AccountSessionManager
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
@Suppress("TooManyFunctions") // Each helper owns one independent account-security mutation.
public class AccountSecurityViewModel @Inject internal constructor(
    private val sessions: AccountSessionManager,
) : ViewModel() {
    private val mutableState = MutableStateFlow(AccountSecurityUiState())
    private val effectChannel = Channel<AccountSecurityEffect>(Channel.BUFFERED)
    private var repository: AccountSecurityRepository? = null

    internal val state: StateFlow<AccountSecurityUiState> = mutableState.asStateFlow()
    internal val effects: Flow<AccountSecurityEffect> = effectChannel.receiveAsFlow()

    internal fun onAction(action: AccountSecurityAction) {
        val reduced = state.value.reduce(action)
        if (reduced != null) {
            mutableState.value = reduced
            return
        }
        if (handleCredentialAction(action)) return
        when (action) {
            is AccountSecurityAction.AccountChanged -> load(action.accountId)

            AccountSecurityAction.ChangePassword -> changePassword()

            AccountSecurityAction.SaveDisplayName ->
                mutate(AccountSecurityEffect.DISPLAY_NAME_CHANGED) {
                    updateDisplayName(state.value.displayName.trim())
                }

            AccountSecurityAction.StartTotpEnrollment ->
                updateState { copy(totpEnrollment = generateTotpEnrollment(username)) }

            AccountSecurityAction.EnableTotp -> enableTotp()

            AccountSecurityAction.DisableTotp -> disableTotp()

            AccountSecurityAction.DismissError -> updateState { copy(error = null) }

            else -> Unit
        }
    }

    private fun handleCredentialAction(action: AccountSecurityAction): Boolean = when (action) {
        is AccountSecurityAction.CreateCredential -> {
            createCredential(action.kind)
            true
        }

        is AccountSecurityAction.RequestCredentialRemoval -> {
            updateState {
                copy(
                    pendingRemovalKind = action.kind,
                    pendingRemovalId = action.credentialId,
                )
            }
            true
        }

        AccountSecurityAction.ConfirmCredentialRemoval -> {
            confirmCredentialRemoval()
            true
        }

        AccountSecurityAction.CancelCredentialRemoval -> {
            updateState { copy(pendingRemovalKind = null, pendingRemovalId = null) }
            true
        }

        AccountSecurityAction.DismissCreatedCredential -> {
            updateState { copy(createdCredential = null, createdCredentialKind = null) }
            true
        }

        else -> false
    }

    private fun confirmCredentialRemoval() {
        val kind = state.value.pendingRemovalKind ?: return
        val credentialId = state.value.pendingRemovalId ?: return
        mutate(AccountSecurityEffect.CREDENTIAL_REMOVED) {
            removeCredential(kind, credentialId)
        }
        updateState { copy(pendingRemovalKind = null, pendingRemovalId = null) }
    }

    private fun load(accountId: String) {
        val activeRepository = sessions.accountSecurityRepository(accountId)
        repository = activeRepository
        if (activeRepository == null || !activeRepository.isSupported) {
            mutableState.value =
                AccountSecurityUiState(accountId = accountId, isSupported = false)
            return
        }
        mutableState.value =
            AccountSecurityUiState(
                accountId = accountId,
                isSupported = true,
                isPasswordAuthentication = activeRepository.isPasswordAuthentication,
                username = activeRepository.username,
                isLoading = true,
            )
        viewModelScope.launch {
            refresh(activeRepository)
            mutableState.update { it.copy(isLoading = false) }
        }
    }

    private suspend fun refresh(activeRepository: AccountSecurityRepository) {
        when (val result = activeRepository.load()) {
            is AppResult.Failure ->
                mutableState.update { it.copy(error = AccountSecurityError.LOAD) }

            is AppResult.Success ->
                mutableState.update {
                    val snapshot = result.value
                    it.copy(
                        totpEnabled = snapshot.totpEnabled,
                        appPasswords = snapshot.appPasswords,
                        apiKeys = snapshot.apiKeys,
                        displayName = snapshot.displayName,
                        encryption = snapshot.encryption,
                    )
                }
        }
    }

    private fun changePassword() {
        val current = state.value
        if (current.currentPassword.isBlank() ||
            current.newPassword.length < MINIMUM_PASSWORD_LENGTH ||
            current.newPassword != current.confirmPassword
        ) {
            updateState { copy(error = AccountSecurityError.PASSWORD_INVALID) }
            return
        }
        mutate(AccountSecurityEffect.PASSWORD_CHANGED, clearPasswords = true) {
            changePassword(current.currentPassword, current.newPassword)
        }
    }

    private fun enableTotp() {
        val current = state.value
        val enrollment = current.totpEnrollment
        if (current.currentPassword.isBlank() ||
            enrollment == null ||
            current.totpCode.length != TOTP_CODE_LENGTH
        ) {
            updateState { copy(error = AccountSecurityError.TOTP_INVALID) }
            return
        }
        mutate(AccountSecurityEffect.TOTP_CHANGED, clearPasswords = true, clearTotp = true) {
            enableTotp(current.currentPassword, enrollment.url, current.totpCode)
        }
    }

    private fun disableTotp() {
        val password = state.value.currentPassword
        if (password.isBlank()) {
            updateState { copy(error = AccountSecurityError.TOTP_INVALID) }
            return
        }
        mutate(AccountSecurityEffect.TOTP_CHANGED, clearPasswords = true, clearTotp = true) {
            disableTotp(password)
        }
    }

    private fun createCredential(kind: SecurityCredentialKind) {
        val current = state.value
        val activeRepository = repository
        if (current.credentialDescription.isBlank()) {
            updateState { copy(error = AccountSecurityError.CREDENTIAL_INVALID) }
            return
        }
        if (activeRepository == null || current.isBusy) return
        val input =
            NewSecurityCredential(
                description = current.credentialDescription.trim(),
                expiresAt = current.credentialExpiresAt.trim().ifEmpty { null },
                allowedIps = current.credentialAllowedIps.toAllowedIps(),
            )
        updateState { copy(isBusy = true, error = null) }
        viewModelScope.launch {
            when (val result = activeRepository.createCredential(kind, input)) {
                is AppResult.Failure -> operationFailed()

                is AppResult.Success -> {
                    mutableState.update {
                        it.copy(
                            isBusy = false,
                            credentialDescription = "",
                            credentialExpiresAt = "",
                            credentialAllowedIps = "",
                            createdCredential = result.value,
                            createdCredentialKind = kind,
                        )
                    }
                    refresh(activeRepository)
                }
            }
        }
    }

    private fun mutate(
        effect: AccountSecurityEffect,
        clearPasswords: Boolean = false,
        clearTotp: Boolean = false,
        operation: suspend AccountSecurityRepository.() -> AppResult<Unit>,
    ) {
        val activeRepository = repository ?: return
        if (state.value.isBusy) return
        updateState { copy(isBusy = true, error = null) }
        viewModelScope.launch {
            when (activeRepository.operation()) {
                is AppResult.Failure -> operationFailed()

                is AppResult.Success -> {
                    mutableState.update {
                        it.afterSuccessfulMutation(clearPasswords, clearTotp)
                    }
                    refresh(activeRepository)
                    effectChannel.send(effect)
                }
            }
        }
    }

    private fun operationFailed() {
        mutableState.update {
            it.copy(isBusy = false, error = AccountSecurityError.OPERATION)
        }
    }

    private inline fun updateState(update: AccountSecurityUiState.() -> AccountSecurityUiState) {
        mutableState.update { it.update() }
    }
}

private fun AccountSecurityUiState.afterSuccessfulMutation(
    clearPasswords: Boolean,
    clearTotp: Boolean,
): AccountSecurityUiState = copy(
    isBusy = false,
    currentPassword = if (clearPasswords) "" else currentPassword,
    newPassword = if (clearPasswords) "" else newPassword,
    confirmPassword = if (clearPasswords) "" else confirmPassword,
    totpEnrollment = if (clearTotp) null else totpEnrollment,
    totpCode = if (clearTotp) "" else totpCode,
)

private fun AccountSecurityUiState.reduce(action: AccountSecurityAction): AccountSecurityUiState? =
    when (action) {
        is AccountSecurityAction.CurrentPasswordChanged ->
            copy(currentPassword = action.value, error = null)

        is AccountSecurityAction.NewPasswordChanged ->
            copy(newPassword = action.value, error = null)

        is AccountSecurityAction.ConfirmPasswordChanged ->
            copy(confirmPassword = action.value, error = null)

        is AccountSecurityAction.DisplayNameChanged ->
            copy(displayName = action.value, error = null)

        is AccountSecurityAction.TotpCodeChanged ->
            copy(totpCode = action.value.filter(Char::isDigit), error = null)

        is AccountSecurityAction.CredentialDescriptionChanged ->
            copy(credentialDescription = action.value, error = null)

        is AccountSecurityAction.CredentialExpiresAtChanged ->
            copy(credentialExpiresAt = action.value, error = null)

        is AccountSecurityAction.CredentialAllowedIpsChanged ->
            copy(credentialAllowedIps = action.value, error = null)

        else -> null
    }

private fun String.toAllowedIps(): List<String> = split(',', '\n')
    .map(String::trim)
    .filter(String::isNotEmpty)
    .distinct()

private const val MINIMUM_PASSWORD_LENGTH = 8
private const val TOTP_CODE_LENGTH = 6
