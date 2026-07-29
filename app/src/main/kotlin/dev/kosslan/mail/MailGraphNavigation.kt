package dev.kosslan.mail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.toRoute
import dev.kosslan.mail.core.data.session.UNIFIED_ACCOUNT_ID
import dev.kosslan.mail.feature.mail.MailRoute
import dev.kosslan.mail.feature.mail.MailboxDirectoryViewModel

internal fun NavGraphBuilder.mailGraph(
    navController: NavHostController,
    appState: AppUiState,
    accountId: String,
    onAccountSelect: (String) -> Unit,
    onNotificationConsume: () -> Unit,
) {
    navigation<MailGraph>(startDestination = MailDestination()) {
        mailDestination(
            navController,
            appState,
            accountId,
            onAccountSelect,
            onNotificationConsume,
        )
        unifiedInboxDestination(navController, appState, accountId, onAccountSelect)
    }
}

private fun NavGraphBuilder.mailDestination(
    navController: NavHostController,
    appState: AppUiState,
    accountId: String,
    onAccountSelect: (String) -> Unit,
    onNotificationConsume: () -> Unit,
) {
    composable<MailDestination> { entry ->
        val destination = entry.toRoute<MailDestination>()
        MailRoute(
            accountId = destination.accountId ?: accountId,
            accounts = appState.accounts,
            initialDeepLink = destination.toMailDeepLink(),
            initialCompose = destination.compose,
            initialMailboxId = destination.mailboxId,
            onDeepLinkConsume = onNotificationConsume,
            navigation =
                mailNavigationActions(
                    navController = navController,
                    onAccountSelect = onAccountSelect,
                ),
            drawerWidth = appState.appearance.mailboxDrawerWidth,
            directoryViewModel = navController.mailGraphScopedDirectory(entry),
        )
    }
}

private fun NavGraphBuilder.unifiedInboxDestination(
    navController: NavHostController,
    appState: AppUiState,
    accountId: String,
    onAccountSelect: (String) -> Unit,
) {
    composable<UnifiedInboxDestination> { entry ->
        MailRoute(
            accountId = UNIFIED_ACCOUNT_ID,
            accounts = appState.accounts,
            // The merged inbox is not an account, so new mail and the send
            // queue go out on the default account; a reply still uses the
            // account that owns the message.
            composeAccountId = appState.composeAccountId(accountId),
            navigation =
                mailNavigationActions(
                    navController = navController,
                    onAccountSelect = onAccountSelect,
                ),
            drawerWidth = appState.appearance.mailboxDrawerWidth,
            directoryViewModel = navController.mailGraphScopedDirectory(entry),
        )
    }
}

private fun AppUiState.composeAccountId(fallbackAccountId: String): String =
    accounts.firstOrNull { it.isDefault && it.id in connectedAccountIds }?.id
        ?: connectedAccountId
        ?: fallbackAccountId

/**
 * One shared drawer directory for the whole mail graph; per-entry view models
 * would each re-collect every account's mailbox tree after a unified push.
 */
@Composable
private fun NavHostController.mailGraphScopedDirectory(
    entry: NavBackStackEntry,
): MailboxDirectoryViewModel = hiltViewModel(
    remember(entry) { getBackStackEntry(MailGraph) },
)
