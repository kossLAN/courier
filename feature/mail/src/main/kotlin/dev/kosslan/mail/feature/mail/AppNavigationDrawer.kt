package dev.kosslan.mail.feature.mail

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.kosslan.mail.core.model.AccountSummary
import dev.kosslan.mail.core.model.Mailbox
import dev.kosslan.mail.core.model.MailboxDrawerWidth
import kotlinx.coroutines.launch

/**
 * The one navigation drawer for the whole app, wrapped around the navigation
 * host so every page pulls out the same directory with the same gesture and
 * the same animation. The mailbox directory stays collected here across
 * destination changes, so opening it on any page is instant.
 */
@Composable
public fun AppNavigationDrawer(
    accounts: List<AccountSummary>,
    navigation: MailNavigationActions,
    drawerWidth: MailboxDrawerWidth,
    onMailboxSelect: (accountId: String, mailboxId: String) -> Unit,
    modifier: Modifier = Modifier,
    drawerState: DrawerState = rememberDrawerState(DrawerValue.Closed),
    directoryViewModel: MailboxDirectoryViewModel = hiltViewModel(),
    content: @Composable () -> Unit,
) {
    val directory by directoryViewModel.state.collectAsStateWithLifecycle()
    AppNavigationDrawerScaffold(
        accounts = accounts,
        accountMailboxes = directory.accountMailboxes,
        navigation = navigation,
        drawerWidth = drawerWidth,
        onMailboxSelect = onMailboxSelect,
        modifier = modifier,
        drawerState = drawerState,
        content = content,
    )
}

/** The drawer shell under [AppNavigationDrawer], with its data made explicit. */
@Composable
internal fun AppNavigationDrawerScaffold(
    accounts: List<AccountSummary>,
    accountMailboxes: Map<String, List<Mailbox>>,
    navigation: MailNavigationActions,
    drawerWidth: MailboxDrawerWidth,
    onMailboxSelect: (accountId: String, mailboxId: String) -> Unit,
    modifier: Modifier = Modifier,
    drawerState: DrawerState = rememberDrawerState(DrawerValue.Closed),
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val closeDrawer: () -> Unit = { scope.launch { drawerState.close() } }
    MailboxDrawer(
        drawerState = drawerState,
        width = drawerWidth,
        accounts = accounts,
        accountMailboxes = accountMailboxes,
        onClose = closeDrawer,
        onMailboxSelect = { accountId, mailboxId ->
            closeDrawer()
            onMailboxSelect(accountId, mailboxId)
        },
        // The drawer outlives every destination now, so each of its actions
        // has to put it away before leaving.
        navigation = navigation.closingWith(closeDrawer),
        modifier = modifier,
    ) {
        Box {
            content()
            DrawerEdgeGestureExclusion()
        }
    }
    DrawerBackSuppressor(drawerState)
}

/** Every drawer destination closes the drawer before it navigates. */
private fun MailNavigationActions.closingWith(close: () -> Unit): MailNavigationActions =
    MailNavigationActions(
        onAccountSelect = { accountId ->
            close()
            onAccountSelect(accountId)
        },
        onOpenAccountMailbox = { accountId, mailboxId ->
            close()
            onOpenAccountMailbox(accountId, mailboxId)
        },
        onOpenUnifiedInbox = {
            close()
            onOpenUnifiedInbox()
        },
        onOpenCalendar = {
            close()
            onOpenCalendar()
        },
        onOpenContacts = {
            close()
            onOpenContacts()
        },
        onOpenSettings = {
            close()
            onOpenSettings()
        },
    )

/**
 * Back deliberately never opens or closes the drawer; it closes from the
 * scrim, a swipe, or a selection. Consuming back while the drawer is open or
 * still opening outranks both the drawer's own predictive-back handling and
 * every destination handler registered inside [content], because this is the
 * last back callback the surface registers.
 */
@Composable
private fun DrawerBackSuppressor(drawerState: DrawerState) {
    BackHandler(
        enabled = drawerState.isOpen || drawerState.targetValue == DrawerValue.Open,
    ) {
        // An open drawer deliberately ignores back.
    }
}
