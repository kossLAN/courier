package dev.kosslan.mail.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/** Returns the narrow vertical spacing used between connected Material group items. */
public fun materialGroupArrangement(): Arrangement.Vertical =
    Arrangement.spacedBy(MATERIAL_GROUP_SPACING)

/** Returns a connected group shape for [index] within [itemCount]. */
public fun materialGroupShape(index: Int, itemCount: Int): Shape = when {
    itemCount <= 1 -> RoundedCornerShape(MATERIAL_GROUP_OUTER_CORNER)

    index == 0 ->
        RoundedCornerShape(
            topStart = MATERIAL_GROUP_OUTER_CORNER,
            topEnd = MATERIAL_GROUP_OUTER_CORNER,
            bottomStart = MATERIAL_GROUP_INNER_CORNER,
            bottomEnd = MATERIAL_GROUP_INNER_CORNER,
        )

    index == itemCount - 1 ->
        RoundedCornerShape(
            topStart = MATERIAL_GROUP_INNER_CORNER,
            topEnd = MATERIAL_GROUP_INNER_CORNER,
            bottomStart = MATERIAL_GROUP_OUTER_CORNER,
            bottomEnd = MATERIAL_GROUP_OUTER_CORNER,
        )

    else -> RoundedCornerShape(MATERIAL_GROUP_INNER_CORNER)
}

private val MATERIAL_GROUP_SPACING = 2.dp
private val MATERIAL_GROUP_OUTER_CORNER = 20.dp
private val MATERIAL_GROUP_INNER_CORNER = 4.dp
