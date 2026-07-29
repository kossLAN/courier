package dev.kosslan.mail.feature.mail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.model.EmailSummary
import dev.kosslan.mail.core.model.MailDraft
import dev.kosslan.mail.core.ui.R as CoreUiR

@Composable
internal fun InboxScreen(
    state: MailUiState,
    onOpenMailboxes: () -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onEmailSelect: (EmailSummary) -> Unit,
    onFlagChange: (EmailSummary, Boolean) -> Unit,
    onDelete: (EmailSummary) -> Unit,
    onCompose: () -> Unit,
    onOpenSendQueue: () -> Unit,
    onOpenDrafts: () -> Unit,
    onSearchChange: (String) -> Unit,
    onFilterSelect: (InboxFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            CompactMailHeader(
                // The merged inbox is one synthetic mailbox with no server
                // name, so the screen titles it instead of the data layer.
                title =
                    if (state.isUnified()) {
                        stringResource(R.string.mail_unified_inbox)
                    } else {
                        state.mailboxes
                            .firstOrNull { it.id == state.selectedMailboxId }
                            ?.name
                            ?: stringResource(R.string.mail_default_mailbox)
                    },
                navigationIcon = CoreUiR.drawable.ic_app_menu,
                navigationDescription = stringResource(R.string.mail_mailboxes),
                onNavigationClick = onOpenMailboxes,
            )
        },
        floatingActionButton = { InboxComposeFab(onCompose) },
        bottomBar = {
            InboxBottomDock(
                searchQuery = state.searchQuery,
                selectedFilter = state.inboxFilter,
                onSearchChange = onSearchChange,
                onFilterSelect = onFilterSelect,
                action = {
                    InboxOverflowMenu(
                        hasDrafts = state.drafts.isNotEmpty(),
                        // The send queue belongs to one account; the merged
                        // inbox would show a partial list as if it were whole.
                        hasSendQueue = !state.isUnified(),
                        isRefreshing = state.isRefreshing,
                        onOpenDrafts = onOpenDrafts,
                        onOpenSendQueue = onOpenSendQueue,
                        onRefresh = onRefresh,
                    )
                },
            )
        },
    ) { innerPadding ->
        InboxContent(
            state = state,
            onRefresh = onRefresh,
            onLoadMore = onLoadMore,
            onEmailSelect = onEmailSelect,
            onFlagChange = onFlagChange,
            onDelete = onDelete,
            modifier = Modifier.fillMaxSize().padding(innerPadding),
        )
    }
}

@Composable
private fun InboxOverflowMenu(
    hasDrafts: Boolean,
    hasSendQueue: Boolean,
    isRefreshing: Boolean,
    onOpenDrafts: () -> Unit,
    onOpenSendQueue: () -> Unit,
    onRefresh: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                painter = painterResource(CoreUiR.drawable.ic_app_more_vert),
                contentDescription = stringResource(R.string.mail_more_actions),
            )
        }
        DockMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (hasDrafts) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.mail_drafts)) },
                    onClick = {
                        expanded = false
                        onOpenDrafts()
                    },
                )
            }
            if (hasSendQueue) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.mail_scheduled)) },
                    onClick = {
                        expanded = false
                        onOpenSendQueue()
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.mail_refresh)) },
                enabled = !isRefreshing,
                onClick = {
                    expanded = false
                    onRefresh()
                },
            )
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun InboxContent(
    state: MailUiState,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onEmailSelect: (EmailSummary) -> Unit,
    onFlagChange: (EmailSummary, Boolean) -> Unit,
    onDelete: (EmailSummary) -> Unit,
    modifier: Modifier = Modifier,
) {
    val visibleEmails = state.visibleEmails()
    Column(modifier = modifier) {
        ConnectivityStatus(state.isOnline, state.pendingMutationCount)
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.weight(1f),
        ) {
            if (visibleEmails.isEmpty() && !state.isRefreshing) {
                EmptyMailbox(
                    filtering =
                        state.searchQuery.isNotBlank() || state.inboxFilter != InboxFilter.ALL,
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .wrapContentSize(Alignment.Center),
                )
            } else {
                val senderFavicon =
                    remember(state.senderFavicons, state.showSenderFavicons) {
                        senderFaviconLookup(state.senderFavicons, state.showSenderFavicons)
                    }
                EmailList(
                    emails = visibleEmails,
                    now = state.now,
                    onEmailSelect = onEmailSelect,
                    onFlagChange = onFlagChange,
                    onDelete = onDelete,
                    senderFavicon = senderFavicon,
                    isLoadingMore = state.isLoadingMore,
                    onLoadMore = onLoadMore,
                )
            }
        }
    }
}

@Composable
private fun ConnectivityStatus(
    isOnline: Boolean,
    pendingMutationCount: Int,
    modifier: Modifier = Modifier,
) {
    if (isOnline && pendingMutationCount == 0) return
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
            if (!isOnline) {
                Text(
                    stringResource(R.string.mail_offline),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            if (pendingMutationCount > 0) {
                Text(
                    pluralStringResource(
                        R.plurals.mail_pending_changes,
                        pendingMutationCount,
                        pendingMutationCount,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

@Composable
private fun EmptyMailbox(filtering: Boolean, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text =
                stringResource(
                    if (filtering) R.string.mail_no_results else R.string.mail_empty_title,
                ),
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            text =
                stringResource(
                    if (filtering) R.string.mail_no_results_body else R.string.mail_empty_body,
                ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}
