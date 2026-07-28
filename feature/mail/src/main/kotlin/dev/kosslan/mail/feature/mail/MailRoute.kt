package dev.kosslan.mail.feature.mail

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.kosslan.mail.core.model.AccountSummary
import dev.kosslan.mail.core.model.Mailbox
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow

/** Hosts account-scoped mail state and Android link/document effects. */
@Composable
public fun MailRoute(
    accountId: String,
    accounts: List<AccountSummary> = emptyList(),
    initialDeepLink: MailDeepLink? = null,
    initialCompose: Boolean = false,
    initialMailboxId: String? = null,
    onUnifiedReturn: (() -> Unit)? = null,
    onDeepLinkConsume: () -> Unit = {},
    navigation: MailNavigationActions = MailNavigationActions(),
    viewModel: MailViewModel = hiltViewModel(),
    composeViewModel: ComposeViewModel = hiltViewModel(),
    directoryViewModel: MailboxDirectoryViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val composeState by composeViewModel.state.collectAsStateWithLifecycle()
    val directory by directoryViewModel.state.collectAsStateWithLifecycle()
    var composeRequest by remember { mutableStateOf<ComposeRequest?>(null) }
    var showScheduled by remember { mutableStateOf(false) }
    var showDrafts by remember { mutableStateOf(false) }
    var undoDraftId by remember { mutableStateOf<String?>(null) }
    val unknownSender = stringResource(R.string.mail_unknown_sender)
    val startCompose: (ComposeRequest) -> Unit = { request ->
        composeViewModel.onAction(ComposeAction.Start(accountId, request, unknownSender))
        composeRequest = request
    }

    MailLaunchTargetEffect(
        accountId = accountId,
        initialDeepLink = initialDeepLink,
        initialCompose = initialCompose,
        initialMailboxId = initialMailboxId,
        onAction = viewModel::onAction,
        onStartCompose = { startCompose(ComposeRequest()) },
        onDeepLinkConsume = onDeepLinkConsume,
    )
    MailPlatformEffects(effects = viewModel.effects, onAction = viewModel::onAction)
    UndoSendDismissEffect(undoDraftId) { undoDraftId = null }
    MailSurfaceHost(
        surface =
            when {
                composeRequest != null -> MailSurfaceKind.COMPOSE
                showScheduled -> MailSurfaceKind.SCHEDULED
                showDrafts -> MailSurfaceKind.DRAFTS
                else -> MailSurfaceKind.MAIL
            },
        accountId = accountId,
        state = state,
        composeState = composeState,
        composeEffects = composeViewModel.effects,
        onComposeAction = composeViewModel::onAction,
        onCloseCompose = {
            composeViewModel.onAction(ComposeAction.EditorClosed)
            composeRequest = null
        },
        onQueue = { undoDraftId = it },
        onScheduledBack = { showScheduled = false },
        onDraftsBack = { showDrafts = false },
        onAction = viewModel::onAction,
        onUnifiedReturn = unifiedThreadExit(onUnifiedReturn, initialDeepLink, state),
        onCompose = startCompose,
        onOpenSendQueue = { showScheduled = true },
        onOpenDrafts = { showDrafts = true },
        undoDraftId = undoDraftId,
        onDismissQueuedSend = { undoDraftId = null },
        accounts = accounts,
        accountMailboxes = directory.accountMailboxes.including(accountId, state.mailboxes),
        navigation = navigation,
    )
}

/** Auto-dismisses the undo-send snackbar once its window has passed. */
@Composable
private fun UndoSendDismissEffect(undoDraftId: String?, onExpire: () -> Unit) {
    val currentOnExpire by rememberUpdatedState(onExpire)
    LaunchedEffect(undoDraftId) {
        if (undoDraftId != null) {
            delay(UNDO_SEND_SNACKBAR_MILLIS)
            currentOnExpire()
        }
    }
}

/**
 * The graph-scoped directory accumulates one account at a time, so this entry's
 * own tree can still be missing from it on the first frames; its own state
 * already has it.
 */
private fun Map<String, List<Mailbox>>.including(
    accountId: String,
    mailboxes: List<Mailbox>,
): Map<String, List<Mailbox>> =
    if (containsKey(accountId)) this else this + (accountId to mailboxes)

/**
 * Returning to the unified inbox is only right while the deep-linked
 * conversation itself is open; threads opened later from this entry's drawer
 * go back to their own message list instead.
 */
private fun unifiedThreadExit(
    onUnifiedReturn: (() -> Unit)?,
    initialDeepLink: MailDeepLink?,
    state: MailUiState,
): (() -> Unit)? = onUnifiedReturn?.takeIf {
    initialDeepLink != null &&
        state.thread?.selectedSummary?.threadId == initialDeepLink.threadId
}

/**
 * Applies the entry's launch target once: a spurious re-key must not replay
 * the deep link or restart compose over an in-progress draft, while account
 * activation and the mailbox selection run on every account change — the
 * ViewModel does not survive process death, so they must be re-appliable.
 */
@Composable
private fun MailLaunchTargetEffect(
    accountId: String,
    initialDeepLink: MailDeepLink?,
    initialCompose: Boolean,
    initialMailboxId: String?,
    onAction: (MailAction) -> Unit,
    onStartCompose: () -> Unit,
    onDeepLinkConsume: () -> Unit,
) {
    val currentOnAction by rememberUpdatedState(onAction)
    val currentOnStartCompose by rememberUpdatedState(onStartCompose)
    val currentOnDeepLinkConsume by rememberUpdatedState(onDeepLinkConsume)
    var consumed by rememberSaveable(
        accountId,
        initialDeepLink,
        initialCompose,
        initialMailboxId,
    ) { mutableStateOf(false) }
    LaunchedEffect(accountId, initialDeepLink, initialCompose, initialMailboxId) {
        currentOnAction(MailAction.AccountChanged(accountId))
        initialMailboxId?.let { currentOnAction(MailAction.MailboxSelected(it)) }
        if (consumed) return@LaunchedEffect
        consumed = true
        if (initialCompose) {
            currentOnStartCompose()
        }
        initialDeepLink?.let {
            currentOnAction(MailAction.NotificationSelected(it))
            currentOnDeepLinkConsume()
        }
    }
}

@Composable
private fun MailSurfaceHost(
    surface: MailSurfaceKind,
    accountId: String,
    state: MailUiState,
    composeState: ComposeUiState,
    composeEffects: Flow<ComposeEffect>,
    onComposeAction: (ComposeAction) -> Unit,
    onCloseCompose: () -> Unit,
    onQueue: (String?) -> Unit,
    onScheduledBack: () -> Unit,
    onDraftsBack: () -> Unit,
    onAction: (MailAction) -> Unit,
    onUnifiedReturn: (() -> Unit)?,
    onCompose: (ComposeRequest) -> Unit,
    onOpenSendQueue: () -> Unit,
    onOpenDrafts: () -> Unit,
    undoDraftId: String?,
    onDismissQueuedSend: () -> Unit,
    accounts: List<AccountSummary>,
    accountMailboxes: Map<String, List<Mailbox>>,
    navigation: MailNavigationActions,
) {
    AnimatedContent(
        targetState = surface,
        transitionSpec = {
            mailContentTransform(if (targetState == MailSurfaceKind.MAIL) -1 else 1)
        },
        label = "mail-surface",
    ) { kind ->
        when (kind) {
            MailSurfaceKind.COMPOSE ->
                ComposeRoute(
                    state = composeState,
                    effects = composeEffects,
                    onAction = onComposeAction,
                    onClose = onCloseCompose,
                    onQueue = onQueue,
                )

            MailSurfaceKind.SCHEDULED ->
                ScheduledRoute(accountId = accountId, onBack = onScheduledBack)

            MailSurfaceKind.DRAFTS ->
                DraftsScreen(
                    drafts = state.drafts,
                    now = state.now,
                    onBack = onDraftsBack,
                    onDraftSelect = { draft ->
                        onCompose(ComposeRequest(mode = draft.mode, draftId = draft.id))
                    },
                )

            MailSurfaceKind.MAIL ->
                MailSurface(
                    state = state,
                    onAction = onAction,
                    onUnifiedReturn = onUnifiedReturn,
                    onCompose = onCompose,
                    onOpenSendQueue = onOpenSendQueue,
                    onOpenDrafts = onOpenDrafts,
                    undoDraftId = undoDraftId,
                    onCancelQueuedSend = { onComposeAction(ComposeAction.CancelQueuedSend(it)) },
                    onDismissQueuedSend = onDismissQueuedSend,
                    accounts = accounts,
                    accountMailboxes = accountMailboxes,
                    activeAccountId = accountId,
                    navigation = navigation,
                )
        }
    }
}

private enum class MailSurfaceKind {
    MAIL,
    COMPOSE,
    SCHEDULED,
    DRAFTS,
}

@Composable
private fun MailSurface(
    state: MailUiState,
    onAction: (MailAction) -> Unit,
    onUnifiedReturn: (() -> Unit)?,
    onCompose: (ComposeRequest) -> Unit,
    onOpenSendQueue: () -> Unit,
    onOpenDrafts: () -> Unit,
    undoDraftId: String?,
    onCancelQueuedSend: (String) -> Unit,
    onDismissQueuedSend: () -> Unit,
    accounts: List<AccountSummary>,
    accountMailboxes: Map<String, List<Mailbox>>,
    activeAccountId: String?,
    navigation: MailNavigationActions,
) {
    var showMailboxes by rememberSaveable { mutableStateOf(false) }
    MailBackHandler(state, showMailboxes, { showMailboxes = false }, onAction, onUnifiedReturn)
    AnimatedContent(
        targetState = showMailboxes,
        transitionSpec = { mailContentTransform(if (targetState) -1 else 1) },
        label = "mailbox-navigation",
    ) { mailboxesVisible ->
        if (mailboxesVisible) {
            MailboxNavigationScreen(
                accounts = accounts,
                accountMailboxes = accountMailboxes,
                onBack = { showMailboxes = false },
                onMailboxSelect = { selectedAccountId, mailboxId ->
                    showMailboxes = false
                    // This entry already owns its account's repository, so
                    // staying inside it avoids a navigation round trip that
                    // would rebuild the list for the mailbox next door.
                    if (selectedAccountId == activeAccountId) {
                        onAction(MailAction.MailboxSelected(mailboxId))
                    } else {
                        navigation.onOpenAccountMailbox(selectedAccountId, mailboxId)
                    }
                },
                navigation = navigation,
            )
        } else {
            MailScreen(
                state = state,
                onAction = onAction,
                onOpenMailboxes = { showMailboxes = true },
                onCompose = onCompose,
                onOpenSendQueue = onOpenSendQueue,
                onOpenDrafts = onOpenDrafts,
                pendingSendUndoAvailable = undoDraftId != null,
                onUndoSend = {
                    undoDraftId?.let(onCancelQueuedSend)
                    onDismissQueuedSend()
                },
                onDismissSendUndo = onDismissQueuedSend,
                onThreadExit = onUnifiedReturn,
            )
        }
    }
}

@Composable
private fun MailBackHandler(
    state: MailUiState,
    mailboxesVisible: Boolean,
    onCloseMailboxes: () -> Unit,
    onAction: (MailAction) -> Unit,
    onUnifiedReturn: (() -> Unit)?,
) {
    BackHandler(enabled = state.thread != null || mailboxesVisible) {
        when {
            mailboxesVisible -> onCloseMailboxes()

            // A mail opened from the unified inbox goes back to it instead
            // of stopping at the owning account's message list.
            onUnifiedReturn != null -> onUnifiedReturn()

            else -> onAction(MailAction.BackToInbox)
        }
    }
}

/** Shared fade-plus-slide used by every full-screen swap inside the mail feature. */
internal fun mailContentTransform(direction: Int): ContentTransform = (
    fadeIn(tween(MAILBOX_NAVIGATION_FADE_MILLIS)) +
        slideInHorizontally(tween(MAILBOX_NAVIGATION_SLIDE_MILLIS)) {
            direction * it / MAILBOX_NAVIGATION_OFFSET_DIVISOR
        }
    ) togetherWith (
    fadeOut(tween(MAILBOX_NAVIGATION_FADE_MILLIS)) +
        slideOutHorizontally(tween(MAILBOX_NAVIGATION_SLIDE_MILLIS)) {
            -direction * it / MAILBOX_NAVIGATION_OFFSET_DIVISOR
        }
    )

private const val UNDO_SEND_SNACKBAR_MILLIS = 5_000L
internal const val MAILBOX_NAVIGATION_FADE_MILLIS = 90
internal const val MAILBOX_NAVIGATION_SLIDE_MILLIS = 160
internal const val MAILBOX_NAVIGATION_OFFSET_DIVISOR = 6
