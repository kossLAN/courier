package dev.kosslan.mail.feature.calendar.event

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import dev.kosslan.mail.core.model.Calendar
import dev.kosslan.mail.core.model.CalendarEvent
import dev.kosslan.mail.feature.calendar.CalendarUiState

internal fun CalendarUiState.colorFor(event: CalendarEvent, fallback: Color): Color {
    val calendar =
        event.calendarKeys.firstNotNullOfOrNull { key ->
            calendars.firstOrNull { it.key == key }
        }
    return calendar?.color?.toComposeColor() ?: fallback
}

internal fun Calendar?.displayColor(fallback: Color): Color =
    this?.color?.toComposeColor() ?: fallback

/** Black-or-white content color that stays readable on an event [color] chip. */
internal fun onEventColor(color: Color): Color =
    if (color.luminance() > LIGHT_COLOR_THRESHOLD) Color.Black else Color.White

private fun String.toComposeColor(): Color? {
    val value = removePrefix("#")
    if (value.length != HEX_RGB_LENGTH || value.any { it.digitToIntOrNull(HEX_RADIX) == null }) {
        return null
    }
    return Color(("FF$value").toLong(HEX_RADIX))
}

private const val HEX_RGB_LENGTH: Int = 6
private const val HEX_RADIX: Int = 16
private const val LIGHT_COLOR_THRESHOLD: Float = 0.58f
