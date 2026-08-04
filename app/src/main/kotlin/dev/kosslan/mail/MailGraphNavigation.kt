package dev.kosslan.mail

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.toRoute
import dev.kosslan.mail.core.data.session.UNIFIED_ACCOUNT_ID
import dev.kosslan.mail.feature.mail.MailRoute

internal fun NavGraphBuilder.mailGraph(
    appState: AppUiState,
    accountId: String,
    onNotificationConsume: () -> Unit,
    onOpenDrawer: () -> Unit,
) {
    navigation<MailGraph>(startDestination = MailDestination()) {
        mailDestination(accountId, onNotificationConsume, onOpenDrawer)
        unifiedInboxDestination(appState, accountId, onOpenDrawer)
    }
}

private fun NavGraphBuilder.mailDestination(
    accountId: String,
    onNotificationConsume: () -> Unit,
    onOpenDrawer: () -> Unit,
) {
    composable<MailDestination> { entry ->
        val destination = entry.toRoute<MailDestination>()
        MailRoute(
            accountId = destination.accountId ?: accountId,
            initialDeepLink = destination.toMailDeepLink(),
            initialCompose = destination.compose,
            initialMailboxId = destination.mailboxId,
            onDeepLinkConsume = onNotificationConsume,
            onOpenDrawer = onOpenDrawer,
        )
    }
}

private fun NavGraphBuilder.unifiedInboxDestination(
    appState: AppUiState,
    accountId: String,
    onOpenDrawer: () -> Unit,
) {
    composable<UnifiedInboxDestination> {
        MailRoute(
            accountId = UNIFIED_ACCOUNT_ID,
            // The merged inbox is not an account, so new mail and the send
            // queue go out on the default account; a reply still uses the
            // account that owns the message.
            composeAccountId = appState.composeAccountId(accountId),
            onOpenDrawer = onOpenDrawer,
        )
    }
}

private fun AppUiState.composeAccountId(fallbackAccountId: String): String =
    accounts.firstOrNull { it.isDefault && it.id in connectedAccountIds }?.id
        ?: connectedAccountId
        ?: fallbackAccountId
