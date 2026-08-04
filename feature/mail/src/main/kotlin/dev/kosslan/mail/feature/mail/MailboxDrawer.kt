package dev.kosslan.mail.feature.mail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.DrawerState
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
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
        // The drawer's own draggable is what makes opening and closing follow
        // the finger. It only ever sees drags nothing else claimed: list rows
        // consume their swipe-action drags first, except inside the start-edge
        // strip they leave to the drawer (see the rows' edge dead zone).
        gesturesEnabled = true,
        content = content,
    )
}

/**
 * Marks the drawer's open-edge strip as app-owned, the same way DrawerLayout
 * excludes its drag edge from system gestures. Without it, gesture navigation
 * claims the edge swipe as back while the app still sees enough of the
 * pointer stream to move the drawer — ending with the drawer twitching and
 * back firing at once. Android honors at most ~200dp of exclusion per edge,
 * so swipes high on the screen can still fall to the system; the drawer then
 * simply stays closed for them. The strip carries no pointer input of its
 * own, so it never blocks the content underneath.
 */
@Composable
internal fun BoxScope.DrawerEdgeGestureExclusion() {
    Box(
        Modifier
            .align(Alignment.CenterStart)
            .fillMaxHeight()
            .width(DRAWER_OPEN_EDGE_WIDTH)
            .systemGestureExclusion(),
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

/**
 * The start-edge strip reserved for opening the drawer, matching
 * DrawerLayout's historical edge-grab region. List rows leave drags starting
 * inside it to the drawer.
 */
internal val DRAWER_OPEN_EDGE_WIDTH = 24.dp

internal const val MAILBOX_DRAWER_TEST_TAG = "mailbox_drawer"
