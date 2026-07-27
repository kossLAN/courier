package dev.kosslan.mail.feature.mail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.kosslan.mail.core.data.session.AccountSessionManager
import dev.kosslan.mail.core.model.Mailbox
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.flow.stateIn

/** Every connected account's cached mailbox tree, keyed by account id. */
internal data class MailboxDirectoryUiState(
    val accountMailboxes: Map<String, List<Mailbox>> = emptyMap(),
)

/**
 * Observes the mailbox trees of every connected account so the navigation
 * drawer can list all accounts' mailboxes at once.
 */
@HiltViewModel
public class MailboxDirectoryViewModel @Inject internal constructor(
    accountSessionManager: AccountSessionManager,
) : ViewModel() {
    @OptIn(ExperimentalCoroutinesApi::class)
    internal val state: StateFlow<MailboxDirectoryUiState> =
        accountSessionManager.sessions
            // Session states change identity on every status or error blip;
            // re-subscribe the Room queries only when the set of ready mail
            // repositories actually changes. Compare the repositories by
            // reference: a session re-established in place swaps in a new
            // repository over a fresh store without changing the account ids.
            .map { sessions ->
                sessions.keys.sorted().mapNotNull { accountId ->
                    accountSessionManager
                        .mailRepository(accountId)
                        ?.let { repository -> accountId to repository }
                }
            }.distinctUntilChanged { old, new ->
                old.size == new.size &&
                    old.zip(new).all { (previous, current) ->
                        previous.first == current.first &&
                            previous.second === current.second
                    }
            }.flatMapLatest { repositories ->
                val flows =
                    repositories.map { (accountId, repository) ->
                        repository.observeMailboxes().map { mailboxes ->
                            accountId to mailboxes
                        }
                    }
                if (flows.isEmpty()) {
                    flowOf(MailboxDirectoryUiState())
                } else {
                    // Accumulate per account instead of combine() so one slow
                    // account cannot blank the whole drawer directory.
                    flows
                        .merge()
                        .scan(emptyMap<String, List<Mailbox>>()) { acc, (id, mailboxes) ->
                            acc + (id to mailboxes)
                        }.map(::MailboxDirectoryUiState)
                }
            }.stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(DIRECTORY_STOP_MS),
                MailboxDirectoryUiState(),
            )
}

private const val DIRECTORY_STOP_MS: Long = 5_000
