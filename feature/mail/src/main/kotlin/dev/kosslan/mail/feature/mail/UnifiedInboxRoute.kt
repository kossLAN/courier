package dev.kosslan.mail.feature.mail

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.kosslan.mail.core.model.AccountSummary
import dev.kosslan.mail.core.model.UnifiedEmailSummary

/** Hosts the cache-first inbox aggregated across every connected account. */
@Composable
public fun UnifiedInboxRoute(
    accounts: List<AccountSummary>,
    activeAccountId: String?,
    onEmailSelect: (UnifiedEmailSummary) -> Unit,
    onCompose: () -> Unit,
    navigation: MailNavigationActions,
    viewModel: UnifiedInboxViewModel = hiltViewModel(),
    directoryViewModel: MailboxDirectoryViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val directory by directoryViewModel.state.collectAsStateWithLifecycle()
    var showMailboxes by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = showMailboxes) {
        showMailboxes = false
    }
    AnimatedContent(
        targetState = showMailboxes,
        transitionSpec = { mailContentTransform(if (targetState) -1 else 1) },
        label = "unified-mailbox-navigation",
    ) { mailboxesVisible ->
        if (mailboxesVisible) {
            MailboxNavigationScreen(
                state = null,
                accounts = accounts,
                accountMailboxes = directory.accountMailboxes,
                activeAccountId = activeAccountId,
                unifiedSelected = true,
                onBack = { showMailboxes = false },
                onMailboxSelect = { mailboxId ->
                    activeAccountId?.let { navigation.onOpenAccountMailbox(it, mailboxId) }
                },
                onAccountMailboxSelect = navigation.onOpenAccountMailbox,
                navigation = navigation,
            )
        } else {
            UnifiedInboxScreen(
                state = state,
                onOpenMailboxes = { showMailboxes = true },
                onRefresh = { viewModel.onAction(UnifiedInboxAction.Refresh) },
                onEmailSelect = onEmailSelect,
                onDismissError = { viewModel.onAction(UnifiedInboxAction.DismissError) },
                onSearchChange = { viewModel.onAction(UnifiedInboxAction.SearchChanged(it)) },
                onFilterSelect = {
                    viewModel.onAction(UnifiedInboxAction.InboxFilterSelected(it))
                },
                onCompose = onCompose,
            )
        }
    }
}
