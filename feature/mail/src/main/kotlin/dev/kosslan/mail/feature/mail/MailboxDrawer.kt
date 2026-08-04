package dev.kosslan.mail.feature.mail

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DrawerState
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.model.AccountSummary
import dev.kosslan.mail.core.model.Mailbox
import dev.kosslan.mail.core.model.MailboxDrawerWidth
import kotlin.math.abs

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
        // Gestures stay off while closed so a full-surface drag can never
        // steal the rows' swipe actions; opening belongs to the start-edge
        // swipe alone (see [drawerOpenEdgeSwipe]). While open they enable
        // swiping the drawer away and the scrim's tap-to-close.
        gesturesEnabled = drawerState.isOpen,
        content = content,
    )
}

/**
 * Claims rightward drags that start inside the screen's start edge and opens
 * the mailbox drawer for them, following the classic DrawerLayout edge
 * gesture. It watches the Initial pass so everything underneath keeps
 * working: taps and vertical scrolls pass through untouched, and a row's own
 * swipe action only loses the pointer once the drag is claimed for the
 * drawer.
 */
internal fun Modifier.drawerOpenEdgeSwipe(enabled: Boolean, onOpen: () -> Unit): Modifier =
    if (!enabled) {
        this
    } else {
        pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(pass = PointerEventPass.Initial)
                if (down.position.x > DRAWER_OPEN_EDGE_WIDTH.toPx()) return@awaitEachGesture
                if (awaitRightwardDragPastSlop(down.id, viewConfiguration.touchSlop)) {
                    onOpen()
                    claimRemainingGesture(down.id)
                }
            }
        }
    }

/**
 * Waits for the pointer to travel a rightward touch slop, giving up on
 * release, on a leftward drag, or once the motion is predominantly vertical.
 */
private suspend fun AwaitPointerEventScope.awaitRightwardDragPastSlop(
    pointer: PointerId,
    touchSlop: Float,
): Boolean {
    var totalX = 0f
    var totalY = 0f
    var change = awaitPointerChange(pointer)
    while (change != null) {
        totalX += change.positionChange().x
        totalY += change.positionChange().y
        val vertical = abs(totalY) > touchSlop && abs(totalY) > abs(totalX)
        if (vertical || totalX < -touchSlop) break
        if (totalX > touchSlop) {
            change.consume()
            return true
        }
        change = awaitPointerChange(pointer)
    }
    return false
}

/** Consumes the rest of the gesture so no row underneath also swipes. */
private suspend fun AwaitPointerEventScope.claimRemainingGesture(pointer: PointerId) {
    while (true) {
        val change = awaitPointerChange(pointer) ?: return
        change.consume()
    }
}

private suspend fun AwaitPointerEventScope.awaitPointerChange(
    pointer: PointerId,
): PointerInputChange? = awaitPointerEvent(PointerEventPass.Initial)
    .changes
    .firstOrNull { it.id == pointer }
    ?.takeIf { it.pressed }

/** The one place the configured widths become actual screen fractions. */
internal val MailboxDrawerWidth.fraction: Float
    get() = when (this) {
        MailboxDrawerWidth.PARTIAL -> PARTIAL_DRAWER_WIDTH_FRACTION
        MailboxDrawerWidth.FULL -> FULL_DRAWER_WIDTH_FRACTION
    }

/** Leaves the message list and its scrim visible beside the open drawer. */
private const val PARTIAL_DRAWER_WIDTH_FRACTION = 0.75f
private const val FULL_DRAWER_WIDTH_FRACTION = 1f

/** Matches DrawerLayout's historical edge-grab region. */
private val DRAWER_OPEN_EDGE_WIDTH = 24.dp

internal const val MAILBOX_DRAWER_TEST_TAG = "mailbox_drawer"
