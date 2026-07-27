package dev.kosslan.mail.feature.mail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.model.UnifiedEmailSummary
import dev.kosslan.mail.core.ui.MailTheme
import dev.kosslan.mail.core.ui.R as CoreUiR
import dev.kosslan.mail.core.ui.materialGroupArrangement
import dev.kosslan.mail.core.ui.materialGroupShape

@Composable
internal fun UnifiedInboxScreen(
    state: UnifiedInboxUiState,
    onOpenMailboxes: () -> Unit,
    onRefresh: () -> Unit,
    onEmailSelect: (UnifiedEmailSummary) -> Unit,
    onDismissError: () -> Unit,
    onSearchChange: (String) -> Unit,
    onFilterSelect: (InboxFilter) -> Unit,
    onCompose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            CompactMailHeader(
                title = stringResource(R.string.mail_unified_inbox),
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
                    IconButton(onClick = onRefresh, enabled = !state.isRefreshing) {
                        Icon(
                            painter = painterResource(R.drawable.ic_mail_refresh),
                            contentDescription = stringResource(R.string.mail_refresh),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        UnifiedInboxContent(
            state = state,
            onRefresh = onRefresh,
            onEmailSelect = onEmailSelect,
            onDismissError = onDismissError,
            modifier = Modifier.fillMaxSize().padding(innerPadding),
        )
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun UnifiedInboxContent(
    state: UnifiedInboxUiState,
    onRefresh: () -> Unit,
    onEmailSelect: (UnifiedEmailSummary) -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val visibleEmails = state.visibleEmails()
    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier,
    ) {
        if (visibleEmails.isEmpty() && !state.isRefreshing) {
            UnifiedInboxEmpty(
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
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = emailGroupContentPadding(),
                verticalArrangement = materialGroupArrangement(),
            ) {
                itemsIndexed(
                    items = visibleEmails,
                    key = { _, item -> "${item.accountId}:${item.email.id}" },
                ) { index, attributed ->
                    EmailListItem(
                        email = attributed.email,
                        now = state.now,
                        onClick = { onEmailSelect(attributed) },
                        shape = materialGroupShape(index, visibleEmails.size),
                        accountLabel =
                            stringResource(
                                R.string.mail_account_attribution,
                                attributed.accountName,
                                attributed.accountEmail,
                            ),
                        faviconBytes = senderFavicon(attributed.email.sender?.email),
                    )
                }
            }
        }
        state.error?.let { error ->
            UnifiedInboxErrorSnackbar(
                error = error,
                onDismiss = onDismissError,
                modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
            )
        }
    }
}

@Composable
private fun UnifiedInboxEmpty(filtering: Boolean, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text =
                stringResource(
                    if (filtering) R.string.mail_no_results else R.string.mail_unified_empty_title,
                ),
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            text =
                stringResource(
                    if (filtering) {
                        R.string.mail_no_results_body
                    } else {
                        R.string.mail_unified_empty_body
                    },
                ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun UnifiedInboxErrorSnackbar(
    error: UnifiedInboxError,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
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

private fun UnifiedInboxError.messageResource(): Int = when (this) {
    UnifiedInboxError.AUTHENTICATION -> R.string.mail_error_authentication
    UnifiedInboxError.NETWORK -> R.string.mail_error_network
    UnifiedInboxError.SERVER -> R.string.mail_error_server
    UnifiedInboxError.STORAGE -> R.string.mail_error_storage
}

@Preview(name = "Unified inbox light", showBackground = true)
@Composable
private fun UnifiedInboxLightPreview() {
    MailTheme {
        UnifiedInboxScreen(previewUnifiedInboxState(), {}, {}, {}, {}, {}, {}, {})
    }
}

@Preview(name = "Unified inbox dark", showBackground = true)
@Composable
private fun UnifiedInboxDarkPreview() {
    MailTheme(darkTheme = true) {
        UnifiedInboxScreen(previewUnifiedInboxState(), {}, {}, {}, {}, {}, {}, {})
    }
}

internal fun previewUnifiedInboxState(): UnifiedInboxUiState {
    val emails = previewInboxState().page.emails
    return UnifiedInboxUiState(
        emails =
            listOf(
                UnifiedEmailSummary(
                    accountId = "personal",
                    accountName = "Personal",
                    accountEmail = "person@example.com",
                    email = emails[0],
                ),
                UnifiedEmailSummary(
                    accountId = "work",
                    accountName = "Work",
                    accountEmail = "person@work.example",
                    email = emails[1],
                ),
                UnifiedEmailSummary(
                    accountId = "personal",
                    accountName = "Personal",
                    accountEmail = "person@example.com",
                    email = emails[2],
                ),
            ),
        now = previewInboxState().now,
    )
}
