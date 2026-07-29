package dev.kosslan.mail.feature.mail

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DrawerState
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import dev.kosslan.mail.core.model.AccountSummary
import dev.kosslan.mail.core.model.Mailbox
import dev.kosslan.mail.core.model.MailboxDrawerWidth

/**
 * Holds the mailbox directory as a horizontal drawer over [content].
 *
 * The sheet is a plainly width-constrained composable rather than a
 * `ModalDrawerSheet`: that wrapper applies
 * `sizeIn(maxWidth = DrawerDefaults.MaximumDrawerWidth)` (360dp) inside itself,
 * which no caller modifier can widen, so neither configurable width would
 * survive it. [ModalNavigationDrawer] reads its open and closed anchors from
 * whatever the drawer content measures to, so sizing that content directly is
 * what makes [width] work at all.
 */
@Composable
internal fun MailboxDrawer(
    drawerState: DrawerState,
    width: MailboxDrawerWidth,
    accounts: List<AccountSummary>,
    accountMailboxes: Map<String, List<Mailbox>>,
    onClose: () -> Unit,
    onMailboxSelect: (String, String) -> Unit,
    navigation: MailNavigationActions,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    ModalNavigationDrawer(
        drawerContent = {
            MailboxDrawerContent(
                accounts = accounts,
                accountMailboxes = accountMailboxes,
                onClose = onClose,
                onMailboxSelect = onMailboxSelect,
                navigation = navigation,
                modifier =
                    Modifier
                        .testTag(MAILBOX_DRAWER_TEST_TAG)
                        .fillMaxWidth(width.fraction)
                        .fillMaxHeight(),
            )
        },
        modifier = modifier,
        drawerState = drawerState,
        // A drag across the message list belongs to the rows' swipe actions, and
        // the system edge swipe already opens the drawer by way of back. Keeping
        // gestures live only while the drawer is open lets it be swiped away
        // without letting it steal drags from the list underneath.
        gesturesEnabled = drawerState.isOpen,
        content = content,
    )
}

/** The one place the configured widths become actual screen fractions. */
internal val MailboxDrawerWidth.fraction: Float
    get() = when (this) {
        MailboxDrawerWidth.PARTIAL -> PARTIAL_DRAWER_WIDTH_FRACTION
        MailboxDrawerWidth.FULL -> FULL_DRAWER_WIDTH_FRACTION
    }

/** Leaves the message list and its scrim visible beside the open drawer. */
private const val PARTIAL_DRAWER_WIDTH_FRACTION = 0.75f
private const val FULL_DRAWER_WIDTH_FRACTION = 1f

internal const val MAILBOX_DRAWER_TEST_TAG = "mailbox_drawer"
