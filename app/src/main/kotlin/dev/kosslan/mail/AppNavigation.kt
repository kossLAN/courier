package dev.kosslan.mail

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.navigation.NavHostController
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import dev.kosslan.mail.feature.mail.AppNavigationDrawer
import dev.kosslan.mail.feature.mail.MailDeepLink
import dev.kosslan.mail.feature.mail.MailNavigationActions
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
internal data object MailGraph

@Serializable
internal data class MailDestination(
    val emailId: String? = null,
    val threadId: String? = null,
    val subject: String? = null,
    val compose: Boolean = false,
    val mailboxId: String? = null,
    /**
     * Account this destination belongs to. Without it the entry binds to
     * whatever `connectedAccountId` resolves to while the async account
     * switch is still in flight, sending mailbox and email ids to the wrong
     * repository.
     */
    val accountId: String? = null,
)

/**
 * The merged inbox. It stays a destination of its own so entering it can
 * replace an existing unified entry without popping the account entry
 * underneath, which is what back returns to.
 */
@Serializable
internal data object UnifiedInboxDestination

@Composable
internal fun AccountNavHost(
    appState: AppUiState,
    accountId: String,
    notificationTarget: NotificationTarget?,
    onAccountSelect: (String) -> Unit,
    onAddAccount: () -> Unit,
    onNotificationConsume: () -> Unit,
) {
    val navController = rememberNavController()
    // MainActivity already selects the notification's account; this effect
    // only routes to the destination.
    LaunchedEffect(notificationTarget) {
        notificationTarget?.let { target ->
            navController.navigateToMail(target.toMailDestination())
        }
    }
    val navigation = mailNavigationActions(navController, onAccountSelect)
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    // One drawer above the whole navigation host: every destination shares the
    // same pull-out, the same animation, and the same always-warm directory.
    AppNavigationDrawer(
        accounts = appState.accounts,
        navigation = navigation,
        drawerWidth = appState.appearance.mailboxDrawerWidth,
        onMailboxSelect = navigation.onOpenAccountMailbox,
        drawerState = drawerState,
    ) {
        NavHost(
            navController = navController,
            startDestination = MailGraph,
            enterTransition = {
                fadeIn(tween(NAVIGATION_FADE_IN_MILLIS))
            },
            exitTransition = {
                fadeOut(tween(NAVIGATION_FADE_OUT_MILLIS))
            },
            popEnterTransition = {
                fadeIn(tween(NAVIGATION_FADE_IN_MILLIS))
            },
            popExitTransition = {
                fadeOut(tween(NAVIGATION_FADE_OUT_MILLIS))
            },
        ) {
            mailGraph(
                appState = appState,
                accountId = accountId,
                onNotificationConsume = onNotificationConsume,
                onOpenDrawer = { scope.launch { drawerState.open() } },
            )
            settingsGraph(navController, accountId, onAddAccount)
            appFeatureDestinations(navController, accountId)
        }
    }
}

internal fun NavHostController.navigateToMail(destination: MailDestination) {
    navigate(destination) {
        // Reset the graph so drawer switches replace instead of stacking.
        popUpTo<MailGraph>()
    }
}

private fun NavHostController.navigateToSettings() {
    navigate(SettingsGraph) { keepCurrentMailBelowSettings() }
}

internal fun mailNavigationActions(
    navController: NavHostController,
    onAccountSelect: (String) -> Unit,
): MailNavigationActions = MailNavigationActions(
    onAccountSelect = { selectedAccountId ->
        onAccountSelect(selectedAccountId)
        navController.navigateToMail(MailDestination())
    },
    onOpenAccountMailbox = { selectedAccountId, mailboxId ->
        onAccountSelect(selectedAccountId)
        navController.navigateToMail(
            MailDestination(mailboxId = mailboxId, accountId = selectedAccountId),
        )
    },
    onOpenUnifiedInbox = {
        // Replace any existing unified entry instead of stacking a second
        // one, but never pop the graph itself: that would destroy the
        // account entry underneath, throwing away its loaded list and its
        // ViewModel. Back returns to that entry like any other pop.
        navController.navigate(UnifiedInboxDestination) {
            popUpTo<UnifiedInboxDestination> { inclusive = true }
            launchSingleTop = true
        }
    },
    onOpenCalendar = {
        navController.navigate(CalendarDestination) { launchSingleTop = true }
    },
    onOpenContacts = {
        navController.navigate(ContactsDestination) { launchSingleTop = true }
    },
    onOpenSettings = navController::navigateToSettings,
)

internal fun NavOptionsBuilder.keepCurrentMailBelowSettings() {
    launchSingleTop = true
}

internal fun MailDestination.toMailDeepLink(): MailDeepLink? {
    val validEmailId = emailId
    val validThreadId = threadId
    return if (validEmailId != null && validThreadId != null) {
        MailDeepLink(validEmailId, validThreadId, subject)
    } else {
        null
    }
}

private fun NotificationTarget.toMailDestination(): MailDestination = MailDestination(
    emailId = emailId,
    threadId = threadId,
    subject = subject,
    accountId = accountId,
)

private const val NAVIGATION_FADE_IN_MILLIS = 90
private const val NAVIGATION_FADE_OUT_MILLIS = 60
