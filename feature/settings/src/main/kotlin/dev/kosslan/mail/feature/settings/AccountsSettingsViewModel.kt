package dev.kosslan.mail.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.session.AccountSessionManager
import dev.kosslan.mail.core.model.AccountRegistryState
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

internal data class AccountsSettingsUiState(
    val registry: AccountRegistryState = AccountRegistryState(),
    val hasError: Boolean = false,
)

@HiltViewModel
public class AccountsSettingsViewModel @Inject internal constructor(
    private val accountSessionManager: AccountSessionManager,
) : ViewModel() {
    private val hasError = MutableStateFlow(false)

    internal val state: StateFlow<AccountsSettingsUiState> =
        combine(accountSessionManager.accounts, hasError) { registry, error ->
            AccountsSettingsUiState(registry = registry, hasError = error)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = AccountsSettingsUiState(),
        )

    internal fun removeAccount(accountId: String) {
        viewModelScope.launch {
            hasError.value = accountSessionManager.remove(accountId) is AppResult.Failure
        }
    }

    internal fun dismissError() {
        hasError.value = false
    }
}

private const val STOP_TIMEOUT_MILLIS = 5_000L
