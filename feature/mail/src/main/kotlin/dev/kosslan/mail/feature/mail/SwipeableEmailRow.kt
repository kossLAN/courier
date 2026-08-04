package dev.kosslan.mail.feature.mail

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.model.EmailSummary
import dev.kosslan.mail.core.model.SwipeAction
import dev.kosslan.mail.core.model.SwipeSettings
import dev.kosslan.mail.core.ui.R as CoreUiR
import java.time.Instant
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** One configured swipe action resolved against the row's current state. */
private data class RowSwipeAction(
    val label: String,
    val iconRes: Int,
    val containerColor: Color,
    val contentColor: Color,
    val invoke: () -> Unit,
)

/**
 * A message row between its swipe actions: dragging reveals the direction's
 * configured buttons, and a swipe across most of the row runs the first one
 * directly. A direction with nothing configured does not move.
 */
@Composable
internal fun SwipeEmailListItem(
    email: EmailSummary,
    now: Instant,
    swipe: SwipeSettings,
    actions: EmailRowActions,
    shape: Shape,
    modifier: Modifier = Modifier,
    faviconBytes: ByteArray? = null,
) {
    val leftActions = rowSwipeActions(swipe.leftActions, email, actions)
    val rightActions = rowSwipeActions(swipe.rightActions, email, actions)
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var rowWidth by remember { mutableIntStateOf(0) }
    var rowLeftInRoot by remember { mutableFloatStateOf(0f) }
    val close: () -> Unit = { scope.launch { offset.animateTo(0f) } }
    // The gesture only restarts when a direction's availability flips; the
    // action lists themselves are read through snapshots so a settling swipe
    // always invokes against the row's current read and star state.
    val currentLeft by rememberUpdatedState(leftActions)
    val currentRight by rememberUpdatedState(rightActions)
    Box(
        modifier =
            modifier
                .testTag("email_row_${email.id}")
                .onSizeChanged { rowWidth = it.width }
                .onGloballyPositioned { rowLeftInRoot = it.positionInRoot().x }
                .clip(shape)
                .emailSwipeGestures(
                    offset = offset,
                    leftEnabled = leftActions.isNotEmpty(),
                    rightEnabled = rightActions.isNotEmpty(),
                    leftActions = { currentLeft },
                    rightActions = { currentRight },
                    rowWidth = { rowWidth },
                    rowLeftInRoot = { rowLeftInRoot },
                ),
    ) {
        SwipeActionButtons(
            offset = { offset.value },
            leftActions = leftActions,
            rightActions = rightActions,
            onInvoke = close,
            modifier = Modifier.matchParentSize(),
        )
        Box(modifier = Modifier.offset { IntOffset(offset.value.roundToInt(), 0) }) {
            EmailListItem(
                email = email,
                now = now,
                // A tap on a revealed row closes it instead of opening mail.
                onClick = { if (offset.value == 0f) actions.onSelect(email) else close() },
                onFlagChange = { flagged -> actions.onFlagChange(email, flagged) },
                shape = shape,
                faviconBytes = faviconBytes,
            )
        }
    }
}

/** Maps the configured actions onto this row's labels, colors, and callbacks. */
@Composable
private fun rowSwipeActions(
    configured: List<SwipeAction>,
    email: EmailSummary,
    actions: EmailRowActions,
): List<RowSwipeAction> = configured.map { action ->
    when (action) {
        SwipeAction.DELETE ->
            RowSwipeAction(
                label = stringResource(R.string.mail_delete),
                iconRes = CoreUiR.drawable.ic_app_delete,
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                invoke = { actions.onDelete(email) },
            )

        SwipeAction.SPAM ->
            RowSwipeAction(
                label = stringResource(R.string.mail_spam),
                iconRes = R.drawable.ic_mail_spam,
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                invoke = { actions.onMarkSpam(email) },
            )

        SwipeAction.READ ->
            RowSwipeAction(
                label =
                    stringResource(
                        if (email.isUnread) R.string.mail_mark_read else R.string.mail_mark_unread,
                    ),
                iconRes = R.drawable.ic_mail_mark_unread,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                invoke = { actions.onSetSeen(email, email.isUnread) },
            )

        SwipeAction.STAR ->
            RowSwipeAction(
                label =
                    stringResource(
                        if (email.isFlagged) R.string.mail_unflag else R.string.mail_flag,
                    ),
                iconRes =
                    if (email.isFlagged) {
                        R.drawable.ic_mail_star_filled
                    } else {
                        R.drawable.ic_mail_star_outline
                    },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                invoke = { actions.onFlagChange(email, !email.isFlagged) },
            )
    }
}

/**
 * Claims horizontal drags for the row and settles them on release: past most
 * of the row runs the direction's first action, past half the buttons rests
 * revealed, anything less springs shut.
 *
 * A gesture that starts inside the screen's drawer edge is left entirely
 * untouched — declined at the down event, before any slop is consumed — so
 * the navigation drawer's own draggable can take it and follow the finger.
 */
private fun Modifier.emailSwipeGestures(
    offset: Animatable<Float, *>,
    leftEnabled: Boolean,
    rightEnabled: Boolean,
    leftActions: () -> List<RowSwipeAction>,
    rightActions: () -> List<RowSwipeAction>,
    rowWidth: () -> Int,
    rowLeftInRoot: () -> Float,
): Modifier = pointerInput(leftEnabled, rightEnabled) {
    if (!leftEnabled && !rightEnabled) return@pointerInput
    val buttonWidth = SWIPE_ACTION_WIDTH.toPx()
    val drawerEdge = DRAWER_OPEN_EDGE_WIDTH.toPx()
    val clamp = { value: Float ->
        val width = rowWidth().toFloat()
        value.coerceIn(
            if (leftEnabled) -width else 0f,
            if (rightEnabled) width else 0f,
        )
    }
    coroutineScope {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (rowLeftInRoot() + down.position.x < drawerEdge) return@awaitEachGesture
            val drag =
                awaitHorizontalTouchSlopOrCancellation(down.id) { change, overSlop ->
                    change.consume()
                    launch { offset.snapTo(clamp(offset.value + overSlop)) }
                } ?: return@awaitEachGesture
            val completed =
                horizontalDrag(drag.id) { change ->
                    val delta = change.positionChange().x
                    change.consume()
                    launch { offset.snapTo(clamp(offset.value + delta)) }
                }
            launch {
                if (completed) {
                    offset.settleSwipe(
                        width = rowWidth().toFloat(),
                        revealWidth = buttonWidth,
                        leftActions = leftActions(),
                        rightActions = rightActions(),
                    )
                } else {
                    offset.animateTo(0f)
                }
            }
        }
    }
}

private suspend fun Animatable<Float, *>.settleSwipe(
    width: Float,
    revealWidth: Float,
    leftActions: List<RowSwipeAction>,
    rightActions: List<RowSwipeAction>,
) {
    val side = if (value < 0f) leftActions else rightActions
    val revealed = revealWidth * side.size
    when {
        side.isEmpty() || abs(value) <= revealed / 2 -> animateTo(0f)

        abs(value) > width * FULL_SWIPE_FRACTION -> {
            // Sliding fully out first keeps a destructive primary action
            // reading as a dismissal rather than a flicker.
            animateTo(sign(value) * width)
            side.first().invoke()
            snapTo(0f)
        }

        else -> animateTo(sign(value) * revealed)
    }
}

/**
 * The action buttons a drag uncovers. They sit at their edge under the row at
 * their final size, so the slide reveals them without any per-frame
 * measurement; the first action's color continues past them to color a full
 * swipe. The first action always sits at the outer screen edge.
 */
@Composable
private fun SwipeActionButtons(
    offset: () -> Float,
    leftActions: List<RowSwipeAction>,
    rightActions: List<RowSwipeAction>,
    onInvoke: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val revealedSide by remember { derivedStateOf { sign(offset()) } }
    val actions = if (revealedSide < 0f) leftActions else rightActions
    if (revealedSide == 0f || actions.isEmpty()) return
    val fromEnd = revealedSide < 0f
    Box(modifier = modifier.background(actions.first().containerColor)) {
        Row(
            modifier =
                Modifier
                    .align(if (fromEnd) Alignment.CenterEnd else Alignment.CenterStart)
                    .fillMaxHeight(),
        ) {
            val ordered = if (fromEnd) actions.reversed() else actions
            ordered.forEach { action ->
                SwipeActionButton(
                    action = action,
                    onInvoke = onInvoke,
                    modifier = Modifier.fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
private fun SwipeActionButton(
    action: RowSwipeAction,
    onInvoke: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .width(SWIPE_ACTION_WIDTH)
                .background(action.containerColor)
                .clickable {
                    onInvoke()
                    action.invoke()
                },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(action.iconRes),
            contentDescription = action.label,
            modifier = Modifier.size(22.dp),
            tint = action.contentColor,
        )
    }
}

/** Width of one revealed swipe action button. */
private val SWIPE_ACTION_WIDTH = 64.dp

/** Share of the row a drag must cross to run the primary action directly. */
private const val FULL_SWIPE_FRACTION = 0.55f
