package dev.kosslan.mail.feature.mail

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties

/**
 * Menu popup for actions anchored to the bottom dock.
 *
 * Material's DropdownMenu clamps itself to the window frame that excludes the
 * system bars, so a menu anchored inside the edge-to-edge dock detaches and
 * floats far above its button. This popup pins its bottom edge to the anchor.
 */
@Composable
internal fun DockMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!expanded) {
        return
    }
    val density = LocalDensity.current
    val gap = with(density) { DOCK_MENU_GAP.roundToPx() }
    val edgeMargin = with(density) { DOCK_MENU_EDGE_MARGIN.roundToPx() }
    Popup(
        popupPositionProvider = remember(gap, edgeMargin) {
            DockMenuPositionProvider(gap, edgeMargin)
        },
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true),
    ) {
        Surface(
            modifier = modifier,
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 3.dp,
        ) {
            Column(
                modifier = Modifier.width(IntrinsicSize.Max).padding(vertical = 8.dp),
                content = content,
            )
        }
    }
}

private class DockMenuPositionProvider(private val gap: Int, private val edgeMargin: Int) :
    PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val maxX =
            (windowSize.width - popupContentSize.width - edgeMargin).coerceAtLeast(edgeMargin)
        val x = anchorBounds.left.coerceIn(edgeMargin, maxX)
        val y = (anchorBounds.top - popupContentSize.height - gap).coerceAtLeast(0)
        return IntOffset(x, y)
    }
}

private val DOCK_MENU_GAP = 8.dp
private val DOCK_MENU_EDGE_MARGIN = 12.dp
