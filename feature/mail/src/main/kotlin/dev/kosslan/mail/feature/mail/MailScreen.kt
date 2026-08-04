package dev.kosslan.mail.feature.mail

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.model.ComposeMode

@Composable
internal fun MailScreen(
    state: MailUiState,
    onAction: (MailAction) -> Unit,
    onOpenMailboxes: () -> Unit,
    modifier: Modifier = Modifier,
    onCompose: (ComposeRequest) -> Unit = {},
    onOpenSendQueue: () -> Unit = {},
    onOpenDrafts: () -> Unit = {},
    pendingSendUndoAvailable: Boolean = false,
    onUndoSend: () -> Unit = {},
    onDismissSendUndo: () -> Unit = {},
) {
    Box(modifier = modifier.fillMaxSize()) {
        MailPrimaryContent(
            state,
            onAction,
            onOpenMailboxes,
            onCompose,
            onOpenSendQueue,
            onOpenDrafts,
        )
        val snackbarModifier =
            Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp)
        if (state.error != null) {
            ErrorSnackbar(
                error = state.error,
                onDismiss = { onAction(MailAction.DismissError) },
                modifier = snackbarModifier,
            )
        } else if (pendingSendUndoAvailable) {
            SendUndoSnackbar(
                onUndo = onUndoSend,
                onDismiss = onDismissSendUndo,
                modifier = snackbarModifier,
            )
        }
    }
}

@Composable
private fun MailPrimaryContent(
    state: MailUiState,
    onAction: (MailAction) -> Unit,
    onOpenMailboxes: () -> Unit,
    onCompose: (ComposeRequest) -> Unit,
    onOpenSendQueue: () -> Unit,
    onOpenDrafts: () -> Unit,
) {
    // The exit animation still renders the thread branch after the state
    // clears, so keep the last opened thread around for that frame. Keyed by
    // account so an account switch can never flash another account's thread.
    var lastThread by remember(state.accountId) { mutableStateOf(state.thread) }
    LaunchedEffect(state.thread) {
        if (state.thread != null) lastThread = state.thread
    }
    AnimatedContent(
        targetState = state.thread != null,
        transitionSpec = { mailContentTransform(if (targetState) 1 else -1) },
        label = "mail-thread",
    ) { showThread ->
        val thread = state.thread ?: lastThread
        if (showThread && thread != null) {
            ThreadSurface(
                state = state.copy(thread = thread),
                onAction = onAction,
                onCompose = onCompose,
                onExit = { onAction(MailAction.BackToInbox) },
                // Inflating WebView bodies mid-animation drops frames; show
                // the loading state until the enter settles. Only the enter
                // direction is gated — the exit frame must keep rendering the
                // real content it is sliding away.
                contentReady = transition.currentState != EnterExitState.PreEnter,
            )
        } else {
            InboxScreen(
                state = state,
                onOpenMailboxes = onOpenMailboxes,
                onRefresh = { onAction(MailAction.Refresh) },
                onLoadMore = { onAction(MailAction.LoadMore) },
                rowActions = emailRowActions(onAction, onCompose),
                onCompose = { onCompose(ComposeRequest()) },
                onOpenSendQueue = onOpenSendQueue,
                onOpenDrafts = onOpenDrafts,
                onSearchChange = { onAction(MailAction.SearchChanged(it)) },
                onFilterSelect = { onAction(MailAction.InboxFilterSelected(it)) },
            )
        }
    }
}

/** Routes every message-row verb into [onAction], except draft resumption. */
private fun emailRowActions(
    onAction: (MailAction) -> Unit,
    onCompose: (ComposeRequest) -> Unit,
): EmailRowActions = EmailRowActions(
    onSelect = { email ->
        // A draft email resumes editing instead of opening the read-only
        // conversation.
        if (email.isDraft) {
            onCompose(ComposeRequest(mode = ComposeMode.DRAFT, sourceEmailId = email.id))
        } else {
            onAction(MailAction.EmailSelected(email))
        }
    },
    onFlagChange = { email, flagged -> onAction(MailAction.FlagChanged(email, flagged)) },
    onSetSeen = { email, seen ->
        onAction(if (seen) MailAction.MarkRead(email) else MailAction.MarkUnread(email))
    },
    onDelete = { onAction(MailAction.DeleteEmail(it.key)) },
    onMarkSpam = { onAction(MailAction.MarkSpam(it)) },
)

@Composable
private fun ThreadSurface(
    state: MailUiState,
    onAction: (MailAction) -> Unit,
    onCompose: (ComposeRequest) -> Unit,
    onExit: () -> Unit,
    contentReady: Boolean,
) {
    ThreadScreen(
        state = state,
        onBack = onExit,
        onMessageSelect = { onAction(MailAction.ThreadMessageSelected(it)) },
        onAllowRemoteContent = { onAction(MailAction.AllowRemoteContent) },
        onLinkSelect = { onAction(MailAction.LinkSelected(it)) },
        onAttachmentSelect = { onAction(MailAction.AttachmentSelected(it)) },
        onCompose = { mode, source ->
            onCompose(ComposeRequest(mode = mode, source = source))
        },
        onMarkUnread = {
            onAction(MailAction.MarkUnread(it))
            onExit()
        },
        // Correcting the read state is not a leave-the-thread gesture.
        onMarkRead = { onAction(MailAction.MarkRead(it)) },
        onDelete = {
            onAction(MailAction.DeleteEmail(it.key))
            onExit()
        },
        onFlagChange = { email, flagged ->
            onAction(MailAction.FlagChanged(email, flagged))
        },
        senderFavicon =
            remember(state.senderFavicons, state.showSenderFavicons) {
                senderFaviconLookup(state.senderFavicons, state.showSenderFavicons)
            },
        contentReady = contentReady,
    )
}

@Composable
private fun SendUndoSnackbar(
    onUndo: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Snackbar(
        modifier = modifier,
        action = {
            TextButton(onClick = onUndo) {
                Text(stringResource(R.string.mail_undo))
            }
        },
        dismissAction = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.mail_dismiss))
            }
        },
    ) {
        Text(stringResource(R.string.mail_send_queued))
    }
}

@Composable
private fun ErrorSnackbar(error: MailError, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Snackbar(
        modifier = modifier,
        action = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.mail_dismiss))
            }
        },
        containerColor = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        actionContentColor = MaterialTheme.colorScheme.onErrorContainer,
    ) {
        Text(stringResource(error.messageResource()))
    }
}

private fun MailError.messageResource(): Int = when (this) {
    MailError.SESSION_UNAVAILABLE -> R.string.mail_error_session
    MailError.AUTHENTICATION -> R.string.mail_error_authentication
    MailError.NETWORK -> R.string.mail_error_network
    MailError.RATE_LIMITED -> R.string.mail_error_server_wait
    MailError.SERVER -> R.string.mail_error_server
    MailError.STORAGE -> R.string.mail_error_storage
    MailError.DOWNLOAD -> R.string.mail_error_download
}
