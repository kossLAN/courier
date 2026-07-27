package dev.kosslan.mail.feature.mail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.common.Clock
import dev.kosslan.mail.core.data.avatar.SenderFaviconRepository
import dev.kosslan.mail.core.data.session.AccountSessionManager
import dev.kosslan.mail.core.data.settings.SettingsRepository
import dev.kosslan.mail.core.model.UnifiedEmailSummary
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class UnifiedInboxUiState(
    val emails: List<UnifiedEmailSummary> = emptyList(),
    val searchQuery: String = "",
    val inboxFilter: InboxFilter = InboxFilter.ALL,
    val isRefreshing: Boolean = false,
    val error: UnifiedInboxError? = null,
    val now: Instant = Instant.EPOCH,
    val showSenderFavicons: Boolean = false,
    val senderFavicons: Map<String, ByteArray> = emptyMap(),
)

internal fun UnifiedInboxUiState.visibleEmails(): List<UnifiedEmailSummary> {
    val query = searchQuery.trim()
    return emails.filter { attributed ->
        attributed.email.matches(inboxFilter) &&
            (query.isEmpty() || attributed.email.matches(query))
    }
}

internal enum class UnifiedInboxError {
    AUTHENTICATION,
    NETWORK,
    SERVER,
    STORAGE,
}

internal sealed interface UnifiedInboxAction {
    data object Refresh : UnifiedInboxAction

    data class SearchChanged(val query: String) : UnifiedInboxAction

    data class InboxFilterSelected(val filter: InboxFilter) : UnifiedInboxAction

    data object DismissError : UnifiedInboxAction
}

/** Retains the unified cached timeline and coordinates refreshes across accounts. */
@HiltViewModel
public class UnifiedInboxViewModel @Inject internal constructor(
    private val accountSessionManager: AccountSessionManager,
    private val clock: Clock,
    private val settingsRepository: SettingsRepository,
    senderFaviconRepository: SenderFaviconRepository,
) : ViewModel() {
    private val mutableState =
        MutableStateFlow(
            UnifiedInboxUiState(
                now = Instant.ofEpochMilli(clock.nowEpochMillis()),
            ),
        )
    internal val state: StateFlow<UnifiedInboxUiState> = mutableState.asStateFlow()
    private val senderFaviconController =
        SenderFaviconController(
            scope = viewModelScope,
            repository = senderFaviconRepository,
            onLoaded = { email, bytes ->
                mutableState.update { current ->
                    current.copy(senderFavicons = current.senderFavicons + (email to bytes))
                }
            },
            onCleared = {
                mutableState.update { it.copy(senderFavicons = emptyMap()) }
            },
        )

    init {
        viewModelScope.launch {
            accountSessionManager.observeUnifiedInbox().collect { emails ->
                mutableState.update { it.copy(emails = emails) }
                senderFaviconController.load(emails.map { it.email.sender?.email })
            }
        }
        viewModelScope.launch {
            settingsRepository.observeGlobal().collect { settings ->
                val enabled = settings.privacy.showSenderFavicons
                mutableState.update { it.copy(showSenderFavicons = enabled) }
                senderFaviconController.setEnabled(
                    value = enabled,
                    senderEmails = state.value.emails.map { it.email.sender?.email },
                )
            }
        }
    }

    internal fun onAction(action: UnifiedInboxAction) {
        when (action) {
            UnifiedInboxAction.Refresh -> refresh()

            is UnifiedInboxAction.SearchChanged ->
                mutableState.update { it.copy(searchQuery = action.query) }

            is UnifiedInboxAction.InboxFilterSelected ->
                mutableState.update { it.copy(inboxFilter = action.filter) }

            UnifiedInboxAction.DismissError ->
                mutableState.update { it.copy(error = null) }
        }
    }

    private fun refresh() {
        viewModelScope.launch {
            mutableState.update { it.copy(isRefreshing = true, error = null) }
            val failure =
                accountSessionManager
                    .syncConnected()
                    .values
                    .filterIsInstance<AppResult.Failure>()
                    .firstOrNull()
            mutableState.update {
                it.copy(
                    isRefreshing = false,
                    error = failure?.error?.toUnifiedInboxError(),
                    now = Instant.ofEpochMilli(clock.nowEpochMillis()),
                )
            }
        }
    }
}

private fun AppError.toUnifiedInboxError(): UnifiedInboxError = when (this) {
    is AppError.Authentication -> UnifiedInboxError.AUTHENTICATION

    is AppError.Network, AppError.Offline, is AppError.RateLimited ->
        UnifiedInboxError.NETWORK

    is AppError.Storage -> UnifiedInboxError.STORAGE

    is AppError.Conflict, is AppError.Method, is AppError.Protocol ->
        UnifiedInboxError.SERVER
}
