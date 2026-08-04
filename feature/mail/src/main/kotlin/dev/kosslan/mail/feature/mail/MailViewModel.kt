package dev.kosslan.mail.feature.mail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.common.Clock
import dev.kosslan.mail.core.data.avatar.SenderFaviconRepository
import dev.kosslan.mail.core.data.mail.AttachmentDocumentWriter
import dev.kosslan.mail.core.data.mail.MailMutationResult
import dev.kosslan.mail.core.data.mail.MailRepository
import dev.kosslan.mail.core.data.session.AccountSessionManager
import dev.kosslan.mail.core.data.session.UNIFIED_ACCOUNT_ID
import dev.kosslan.mail.core.data.settings.SettingsRepository
import dev.kosslan.mail.core.model.EmailSummary
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
public class MailViewModel @Inject internal constructor(
    private val accountSessionManager: AccountSessionManager,
    private val clock: Clock,
    private val attachmentDocumentWriter: AttachmentDocumentWriter,
    settingsRepository: SettingsRepository,
    senderFaviconRepository: SenderFaviconRepository,
) : ViewModel() {
    private val mutableState = MutableStateFlow(MailUiState())
    private val effectChannel = Channel<MailEffect>(Channel.BUFFERED)
    private var repository: MailRepository? = null
    private var mailboxJob: Job? = null
    private var emailJob: Job? = null
    private var loadMoreJob: Job? = null
    private var threadJob: Job? = null
    private var connectivityJob: Job? = null
    private var pendingMutationJob: Job? = null
    private var draftJob: Job? = null
    private val senderFavicons =
        MailSettingsBinding(
            scope = viewModelScope,
            settingsRepository = settingsRepository,
            senderFaviconRepository = senderFaviconRepository,
            state = mutableState,
        )
    private val threadLoader = MailThreadLoader(mutableState, senderFavicons)
    private val attachmentController =
        MailAttachmentController(
            writer = attachmentDocumentWriter,
            scope = viewModelScope,
            repository = { repository },
            effects = effectChannel,
            onError = { mutableState.update { it.copy(error = MailError.DOWNLOAD) } },
        )

    internal val state: StateFlow<MailUiState> = mutableState.asStateFlow()
    internal val effects: Flow<MailEffect> = effectChannel.receiveAsFlow()

    internal fun onAction(action: MailAction) {
        if (handleLocalAction(action) || handleMutationAction(action)) {
            return
        }
        when (action) {
            is MailAction.AccountChanged -> activate(action.accountId, action.composeAccountId)

            // The route activates the account before replaying the deep link,
            // so the notification's message is keyed to the entry's account.
            is MailAction.NotificationSelected ->
                state.value.accountId?.let { activeAccountId ->
                    openThread(
                        action.deepLink.toEmailSummary(
                            localAccountId = activeAccountId,
                            receivedAt = Instant.ofEpochMilli(clock.nowEpochMillis()),
                        ),
                    )
                }

            MailAction.Refresh -> refresh()

            MailAction.LoadMore -> loadMore()

            is MailAction.MailboxSelected -> selectMailbox(action.mailboxId)

            is MailAction.EmailSelected -> openThread(action.email)

            is MailAction.AttachmentSelected -> attachmentController.download(action.attachment)

            is MailAction.AttachmentDestinationSelected ->
                attachmentController.save(action.uri)

            else -> Unit
        }
    }

    private fun handleMutationAction(action: MailAction): Boolean {
        when (action) {
            is MailAction.FlagChanged -> mutate { it.setFlagged(action.email.key, action.flagged) }

            is MailAction.MarkUnread -> {
                mutableState.update { it.withThreadSeen(action.email.id, seen = false) }
                mutate { it.setSeen(action.email.key, seen = false) }
            }

            is MailAction.MarkRead -> {
                mutableState.update { it.withThreadSeen(action.email.id, seen = true) }
                mutate { it.setSeen(action.email.key, seen = true) }
            }

            is MailAction.MarkSpam -> mutate { it.moveToJunk(action.email.key) }

            is MailAction.DeleteEmail -> mutate { it.destroyEmail(action.email) }

            else -> return false
        }
        return true
    }

    private fun mutate(operation: suspend (MailRepository) -> AppResult<MailMutationResult>) {
        val activeRepository = repository ?: return
        viewModelScope.launch {
            val result = operation(activeRepository)
            mutableState.update { state -> state.copy(error = result.failureError()) }
        }
    }

    private fun handleLocalAction(action: MailAction): Boolean {
        when (action) {
            is MailAction.SearchChanged ->
                mutableState.update { it.copy(searchQuery = action.query) }

            is MailAction.InboxFilterSelected ->
                mutableState.update { it.copy(inboxFilter = action.filter) }

            MailAction.BackToInbox -> {
                threadJob?.cancel()
                mutableState.update { it.copy(thread = null) }
            }

            is MailAction.ThreadMessageSelected ->
                mutableState.update { state ->
                    state.copy(thread = state.thread?.copy(activeEmailId = action.emailId))
                }

            MailAction.AllowRemoteContent ->
                mutableState.update { state ->
                    state.copy(thread = state.thread?.copy(allowRemoteContent = true))
                }

            is MailAction.LinkSelected ->
                effectChannel.trySend(MailEffect.ConfirmLink(action.url))

            MailAction.DismissError -> mutableState.update { it.copy(error = null) }

            else -> return false
        }
        return true
    }

    private fun activate(accountId: String, composeAccountId: String = accountId) {
        // Re-activation is a no-op only while the account's repository is
        // attached; a missing session must stay retryable or the screen
        // deadlocks on SESSION_UNAVAILABLE.
        if (state.value.accountId == accountId && repository != null) {
            return
        }
        mailboxJob?.cancel()
        emailJob?.cancel()
        loadMoreJob?.cancel()
        threadJob?.cancel()
        connectivityJob?.cancel()
        pendingMutationJob?.cancel()
        draftJob?.cancel()
        repository = accountSessionManager.mailRepositoryFor(accountId)
        mutableState.value =
            MailUiState(
                accountId = accountId,
                error = if (repository == null) MailError.SESSION_UNAVAILABLE else null,
                now = Instant.ofEpochMilli(clock.nowEpochMillis()),
            )
        senderFavicons.activate(accountId)
        val activeRepository = repository
        // The merged inbox has no session of its own, so waiting for one would
        // hang forever; its repository exists as soon as the manager does.
        if (activeRepository == null) {
            return if (accountId == UNIFIED_ACCOUNT_ID) Unit else awaitSession(accountId)
        }
        // Drafts belong to one account even while the merged inbox is open.
        draftJob =
            accountSessionManager.composeRepositories(composeAccountId)?.drafts?.let { drafts ->
                viewModelScope.launch {
                    drafts.observeDrafts().collect { open ->
                        mutableState.update { it.copy(drafts = open) }
                    }
                }
            }
        connectivityJob =
            viewModelScope.launch {
                activeRepository.observeIsOnline().collect { online ->
                    mutableState.update { it.copy(isOnline = online) }
                }
            }
        pendingMutationJob =
            viewModelScope.launch {
                activeRepository.observePendingMutationCount().collect { pending ->
                    mutableState.update { it.copy(pendingMutationCount = pending) }
                }
            }
        mailboxJob =
            viewModelScope.launch {
                activeRepository.observeMailboxes().collect { mailboxes ->
                    mutableState.update { it.copy(mailboxes = mailboxes) }
                    if (state.value.selectedMailboxId == null) {
                        // Default-mailbox initialization must not dismiss a
                        // thread a deep link opened while mailboxes loaded.
                        mailboxes.preferredMailbox()?.let {
                            selectMailbox(it.id, keepThread = true)
                        }
                    }
                }
            }
        refresh()
    }

    /** Waits for the connecting session's repository, then activates for real. */
    private fun awaitSession(accountId: String) {
        mailboxJob =
            viewModelScope.launch {
                accountSessionManager.sessions.first {
                    accountSessionManager.mailRepository(accountId) != null
                }
                activate(accountId)
            }
    }

    private fun selectMailbox(mailboxId: String, keepThread: Boolean = false) {
        val activeRepository = repository ?: return
        // Re-selecting the current mailbox (a re-applied launch target or a
        // drawer tap on the open mailbox) must not clear an open thread or
        // restart the observation.
        if (state.value.selectedMailboxId == mailboxId) return
        emailJob?.cancel()
        loadMoreJob?.cancel()
        mutableState.update {
            it.copy(
                selectedMailboxId = mailboxId,
                searchQuery = "",
                inboxFilter = InboxFilter.ALL,
                isLoadingMore = false,
                thread = if (keepThread) it.thread else null,
                error = null,
            )
        }
        emailJob =
            viewModelScope.launch {
                activeRepository.observeEmails(mailboxId).collect { page ->
                    mutableState.update { it.copy(page = page) }
                    senderFavicons.load(page.emails.map { it.sender?.email })
                }
            }
        viewModelScope.launch {
            mutableState.update { it.copy(isRefreshing = true) }
            val result = activeRepository.refreshEmails(mailboxId)
            mutableState.update {
                it.copy(
                    isRefreshing = false,
                    error = result.failureError(),
                    now = Instant.ofEpochMilli(clock.nowEpochMillis()),
                )
            }
        }
    }

    private fun loadMore() {
        val activeRepository = repository ?: return
        val current = state.value
        val mailboxId = current.selectedMailboxId
        if (mailboxId == null || !current.canLoadMore()) {
            return
        }
        mutableState.update { it.copy(isLoadingMore = true) }
        loadMoreJob =
            viewModelScope.launch {
                val result =
                    activeRepository.refreshEmails(
                        mailboxId = mailboxId,
                        position = current.page.emails.size,
                    )
                mutableState.update {
                    it.copy(isLoadingMore = false, error = result.failureError())
                }
            }
    }

    private fun refresh() {
        val activeRepository = repository ?: return
        // A refresh rebuilds the query from position zero, so a competing
        // append must not land on the rebuilt window.
        loadMoreJob?.cancel()
        viewModelScope.launch {
            mutableState.update {
                it.copy(isRefreshing = true, isLoadingMore = false, error = null)
            }
            val mailboxResult = activeRepository.refreshMailboxes()
            val emailResult =
                state.value.selectedMailboxId?.let { activeRepository.refreshEmails(it) }
            mutableState.update {
                it.copy(
                    isRefreshing = false,
                    error = mailboxResult.failureError() ?: emailResult?.failureError(),
                    now = Instant.ofEpochMilli(clock.nowEpochMillis()),
                )
            }
        }
    }

    private fun openThread(summary: EmailSummary) {
        val activeRepository = repository ?: return
        threadJob?.cancel()
        // Opening a conversation marks the opened message read; the durable
        // mutation queue keeps the server converging even offline.
        val seenSummary = summary.withSeen(true)
        mutableState.update { it.copy(thread = ThreadUiState(seenSummary), error = null) }
        senderFavicons.load(listOf(summary.sender?.email))
        if (summary.isUnread) {
            mutate { it.setSeen(summary.key, seen = true) }
        }
        threadJob =
            viewModelScope.launch {
                threadLoader.load(activeRepository, seenSummary)
            }
    }
}
