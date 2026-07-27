package dev.kosslan.mail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.kosslan.mail.core.data.session.AccountSessionManager
import dev.kosslan.mail.core.data.session.AccountSessionState
import dev.kosslan.mail.core.data.session.AccountSessionStatus
import dev.kosslan.mail.core.data.settings.SettingsRepository
import dev.kosslan.mail.core.model.AccountSummary
import dev.kosslan.mail.core.model.AppearanceSettings
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AppUiState(
    val connectedAccountId: String? = null,
    val connectedAccountIds: Set<String> = emptySet(),
    val accounts: List<AccountSummary> = emptyList(),
    val appearance: AppearanceSettings = AppearanceSettings(),
)

@HiltViewModel
class AppViewModel @Inject constructor(
    accountSessionManager: AccountSessionManager,
    settingsRepository: SettingsRepository,
) : ViewModel() {
    private val sessionManager = accountSessionManager
    private val mutableState = MutableStateFlow(AppUiState())
    val state: StateFlow<AppUiState> = mutableState.asStateFlow()

    // The registry write in selectAccount is async; until it lands, session
    // or settings emissions would revert the optimistic selection and re-key
    // the mail surface back and forth, replaying its launch effects.
    private var pendingSelection: String? = null

    init {
        viewModelScope.launch {
            combine(
                accountSessionManager.sessions,
                accountSessionManager.accounts,
                settingsRepository.observeGlobal(),
            ) { sessions, registry, settings ->
                val connectedIds =
                    sessions.values
                        .filter { it.status == AccountSessionStatus.CONNECTED }
                        .map(AccountSessionState::accountId)
                        .toSet()
                val accounts =
                    registry.accounts.map { account ->
                        val status = sessions[account.id]?.status
                        account.copy(
                            isConnected = status == AccountSessionStatus.CONNECTED,
                            hasError = status == AccountSessionStatus.ERROR,
                        )
                    }
                AppUiState(
                    connectedAccountId =
                        registry.activeAccountId
                            ?.takeIf(connectedIds::contains)
                            ?: accounts.firstOrNull { it.id in connectedIds }?.id,
                    connectedAccountIds = connectedIds,
                    accounts = accounts,
                    appearance = settings.appearance,
                )
            }.collect { state ->
                val pending = pendingSelection?.takeIf { it in state.connectedAccountIds }
                mutableState.value =
                    if (pending != null && state.connectedAccountId != pending) {
                        state.copy(connectedAccountId = pending)
                    } else {
                        pendingSelection = null
                        state
                    }
            }
        }
    }

    fun selectAccount(accountId: String) {
        mutableState.update { state ->
            if (accountId in state.connectedAccountIds) {
                pendingSelection = accountId
                state.copy(connectedAccountId = accountId)
            } else {
                state
            }
        }
        viewModelScope.launch {
            sessionManager.selectAccount(accountId)
        }
    }

    fun onForeground() {
        viewModelScope.launch {
            sessionManager.syncConnected()
        }
    }
}
