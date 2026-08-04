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
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.kosslan.mail.core.model.AccountSummary
import dev.kosslan.mail.core.model.Mailbox
import dev.kosslan.mail.core.model.MailboxDrawerWidth
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** Hosts account-scoped mail state and Android link/document effects. */
@Composable
public fun MailRoute(
    accountId: String,
    accounts: List<AccountSummary> = emptyList(),
    composeAccountId: String = accountId,
    initialDeepLink: MailDeepLink? = null,
    initialCompose: Boolean = false,
    initialMailboxId: String? = null,
    onDeepLinkConsume: () -> Unit = {},
    navigation: MailNavigationActions = MailNavigationActions(),
    drawerWidth: MailboxDrawerWidth = MailboxDrawerWidth.PARTIAL,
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
    // A reply belongs to the server the message came from; outside a
    // conversation, new mail and the send queue belong to the entry's account.
    val actingAccountId = state.thread?.selectedSummary?.localAccountId ?: composeAccountId
    val startCompose: (ComposeRequest) -> Unit = { request ->
        composeViewModel.onAction(ComposeAction.Start(actingAccountId, request, unknownSender))
        composeRequest = request
    }

    MailLaunchTargetEffect(
        accountId = accountId,
        composeAccountId = composeAccountId,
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
        accountId = actingAccountId,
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
        onCompose = startCompose,
        onOpenSendQueue = { showScheduled = true },
        onOpenDrafts = { showDrafts = true },
        undoDraftId = undoDraftId,
        onDismissQueuedSend = { undoDraftId = null },
        accounts = accounts,
        accountMailboxes = directory.accountMailboxes.including(accountId, state),
        activeAccountId = accountId,
        navigation = navigation,
        drawerWidth = drawerWidth,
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
 * already has it. The merged inbox owns no account tree to contribute.
 */
private fun Map<String, List<Mailbox>>.including(
    accountId: String,
    state: MailUiState,
): Map<String, List<Mailbox>> = if (state.isUnified() || containsKey(accountId)) {
    this
} else {
    this + (accountId to state.mailboxes)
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
    composeAccountId: String,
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
        currentOnAction(MailAction.AccountChanged(accountId, composeAccountId))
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
    onCompose: (ComposeRequest) -> Unit,
    onOpenSendQueue: () -> Unit,
    onOpenDrafts: () -> Unit,
    undoDraftId: String?,
    onDismissQueuedSend: () -> Unit,
    accounts: List<AccountSummary>,
    accountMailboxes: Map<String, List<Mailbox>>,
    activeAccountId: String,
    navigation: MailNavigationActions,
    drawerWidth: MailboxDrawerWidth,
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
                    onCompose = onCompose,
                    onOpenSendQueue = onOpenSendQueue,
                    onOpenDrafts = onOpenDrafts,
                    undoDraftId = undoDraftId,
                    onCancelQueuedSend = { onComposeAction(ComposeAction.CancelQueuedSend(it)) },
                    onDismissQueuedSend = onDismissQueuedSend,
                    accounts = accounts,
                    accountMailboxes = accountMailboxes,
                    activeAccountId = activeAccountId,
                    navigation = navigation,
                    drawerWidth = drawerWidth,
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

/** The message list under its mailbox drawer, with back wired between them. */
@Composable
internal fun MailSurface(
    state: MailUiState,
    onAction: (MailAction) -> Unit,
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
    drawerWidth: MailboxDrawerWidth,
) {
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val closeDrawer = { scope.launch { drawerState.close() } }
    MailboxDrawer(
        drawerState = drawerState,
        width = drawerWidth,
        accounts = accounts,
        accountMailboxes = accountMailboxes,
        onClose = { closeDrawer() },
        onMailboxSelect = { selectedAccountId, mailboxId ->
            closeDrawer()
            // This entry already owns its account's repository, so staying
            // inside it avoids a navigation round trip that would rebuild the
            // list for the mailbox next door. The merged inbox owns no account,
            // so it always navigates out.
            if (selectedAccountId == activeAccountId) {
                onAction(MailAction.MailboxSelected(mailboxId))
            } else {
                navigation.onOpenAccountMailbox(selectedAccountId, mailboxId)
            }
        },
        navigation = navigation,
    ) {
        MailScreen(
            state = state,
            onAction = onAction,
            onOpenMailboxes = { scope.launch { drawerState.open() } },
            modifier =
                Modifier.drawerOpenEdgeSwipe(
                    enabled = state.thread == null,
                    onOpen = { scope.launch { drawerState.open() } },
                ),
            onCompose = onCompose,
            onOpenSendQueue = onOpenSendQueue,
            onOpenDrafts = onOpenDrafts,
            pendingSendUndoAvailable = undoDraftId != null,
            onUndoSend = {
                undoDraftId?.let(onCancelQueuedSend)
                onDismissQueuedSend()
            },
            onDismissSendUndo = onDismissQueuedSend,
        )
    }
    MailBackHandler(
        threadOpen = state.thread != null,
        drawerOpen = drawerState.isOpen,
        onAction = onAction,
    )
}

/**
 * Back only ever climbs out of an open conversation; the drawer is
 * deliberately outside its reach and closes from the scrim, a swipe, or a
 * selection instead. Composed after [MailboxDrawer] so this callback
 * registers later and outranks the predictive-back handling
 * `ModalNavigationDrawer` installs while open — otherwise back would close
 * the drawer anyway. With nothing open it stays disabled, letting back reach
 * the navigation host like any other screen.
 */
@Composable
private fun MailBackHandler(
    threadOpen: Boolean,
    drawerOpen: Boolean,
    onAction: (MailAction) -> Unit,
) {
    BackHandler(enabled = threadOpen || drawerOpen) {
        if (!drawerOpen && threadOpen) onAction(MailAction.BackToInbox)
    }
}

/** Shared fade-plus-slide used by every full-screen swap inside the mail feature. */
internal fun mailContentTransform(direction: Int): ContentTransform = (
    fadeIn(tween(MAIL_CONTENT_FADE_MILLIS)) +
        slideInHorizontally(tween(MAIL_CONTENT_SLIDE_MILLIS)) {
            direction * it / MAIL_CONTENT_OFFSET_DIVISOR
        }
    ) togetherWith (
    fadeOut(tween(MAIL_CONTENT_FADE_MILLIS)) +
        slideOutHorizontally(tween(MAIL_CONTENT_SLIDE_MILLIS)) {
            -direction * it / MAIL_CONTENT_OFFSET_DIVISOR
        }
    )

private const val UNDO_SEND_SNACKBAR_MILLIS = 5_000L
private const val MAIL_CONTENT_FADE_MILLIS = 90
private const val MAIL_CONTENT_SLIDE_MILLIS = 160
private const val MAIL_CONTENT_OFFSET_DIVISOR = 6
