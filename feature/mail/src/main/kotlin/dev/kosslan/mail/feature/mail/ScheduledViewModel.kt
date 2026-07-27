package dev.kosslan.mail.feature.mail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.compose.ComposeRepository
import dev.kosslan.mail.core.data.session.AccountSessionManager
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
public class ScheduledViewModel @Inject internal constructor(
    private val accountSessionManager: AccountSessionManager,
) : ViewModel() {
    private val mutableState = MutableStateFlow(ScheduledUiState())
    private var repository: ComposeRepository? = null

    internal val state: StateFlow<ScheduledUiState> = mutableState.asStateFlow()

    internal fun onAction(action: ScheduledAction) {
        when (action) {
            is ScheduledAction.Start -> start(action.accountId)
            is ScheduledAction.Cancel -> cancel(action.submissionId)
            ScheduledAction.Refresh -> refresh()
            ScheduledAction.DismissError -> mutableState.update { it.copy(error = null) }
        }
    }

    private fun start(accountId: String) {
        if (state.value.accountId == accountId) {
            refresh()
            return
        }
        repository = accountSessionManager.composeRepositories(accountId)?.drafts
        mutableState.value = ScheduledUiState(accountId = accountId)
        refresh()
    }

    private fun refresh() {
        val active = repository
        if (active == null) {
            mutableState.update { it.copy(isLoading = false, error = ComposeError.SESSION) }
            return
        }
        viewModelScope.launch {
            mutableState.update { it.copy(isLoading = true, error = null) }
            when (val result = active.scheduledMessages()) {
                is AppResult.Success ->
                    mutableState.update {
                        it.copy(messages = result.value, isLoading = false)
                    }

                is AppResult.Failure ->
                    mutableState.update {
                        it.copy(isLoading = false, error = result.error.toComposeError())
                    }
            }
        }
    }

    private fun cancel(submissionId: String) {
        val active = repository ?: return
        viewModelScope.launch {
            when (val result = active.cancelScheduled(submissionId)) {
                is AppResult.Success -> refresh()

                is AppResult.Failure ->
                    mutableState.update { it.copy(error = result.error.toComposeError()) }
            }
        }
    }
}

internal fun AppError.toComposeError(): ComposeError = when (this) {
    is AppError.Authentication -> ComposeError.SESSION
    is AppError.Network, AppError.Offline, is AppError.RateLimited -> ComposeError.NETWORK
    is AppError.Storage -> ComposeError.STORAGE
    is AppError.Method, is AppError.Protocol, is AppError.Conflict -> ComposeError.SERVER
}
