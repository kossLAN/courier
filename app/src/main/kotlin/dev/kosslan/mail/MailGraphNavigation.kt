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
import dev.kosslan.mail.feature.mail.MailRoute
import dev.kosslan.mail.feature.mail.MailboxDirectoryViewModel
import dev.kosslan.mail.feature.mail.UnifiedInboxRoute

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
        unifiedInboxDestination(
            navController,
            appState,
            accountId,
            onAccountSelect,
        )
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
            onUnifiedReturn =
                if (destination.returnToUnified) {
                    { navController.popBackStack() }
                } else {
                    null
                },
            onDeepLinkConsume = onNotificationConsume,
            navigation =
                mailNavigationActions(
                    navController = navController,
                    onAccountSelect = onAccountSelect,
                ),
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
        UnifiedInboxRoute(
            accounts = appState.accounts,
            activeAccountId = accountId,
            onEmailSelect = { attributed ->
                onAccountSelect(attributed.accountId)
                // Push on top of the unified entry so back returns to it.
                navController.navigate(
                    MailDestination(
                        emailId = attributed.email.id,
                        threadId = attributed.email.threadId,
                        subject = attributed.email.subject,
                        returnToUnified = true,
                        accountId = attributed.accountId,
                    ),
                ) { launchSingleTop = true }
            },
            onCompose = {
                // Push like an email open so closing compose lands back on
                // the unified list instead of popping it.
                navController.navigate(
                    MailDestination(compose = true, returnToUnified = true),
                ) { launchSingleTop = true }
            },
            navigation =
                mailNavigationActions(
                    navController = navController,
                    onAccountSelect = onAccountSelect,
                ),
            directoryViewModel = navController.mailGraphScopedDirectory(entry),
        )
    }
}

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
