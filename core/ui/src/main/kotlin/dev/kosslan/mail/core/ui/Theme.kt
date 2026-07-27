package dev.kosslan.mail.core.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Density
import dev.kosslan.mail.core.model.DisplayDensity
import dev.kosslan.mail.core.model.FontSize

private val LightColors =
    lightColorScheme(
        primary = Blue40,
        onPrimary = androidx.compose.ui.graphics.Color.White,
        primaryContainer = Blue90,
        onPrimaryContainer = Blue10,
        secondary = Teal40,
        onSecondary = androidx.compose.ui.graphics.Color.White,
        secondaryContainer = Teal90,
        onSecondaryContainer = Teal20,
        error = Error40,
        background = Neutral98,
        surface = Neutral98,
        surfaceVariant = Neutral90,
        outline = BlueGrey20,
    )

private val DarkColors =
    darkColorScheme(
        primary = Blue80,
        onPrimary = Blue20,
        primaryContainer = Blue40,
        onPrimaryContainer = Blue90,
        secondary = Teal80,
        onSecondary = Teal20,
        secondaryContainer = Teal40,
        onSecondaryContainer = Teal90,
        error = Error80,
        background = Neutral6,
        surface = Neutral10,
        surfaceVariant = BlueGrey20,
        outline = BlueGrey80,
    )

/**
 * Applies system-derived Material 3 colors when available, with Courier fallback tokens.
 *
 * @param darkTheme whether to use the dark color scheme.
 * @param fontSize application text-scale preference.
 * @param displayDensity application spacing-density preference.
 * @param content content rendered inside the app theme.
 */
@Composable
public fun MailTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    fontSize: FontSize = FontSize.MEDIUM,
    displayDensity: DisplayDensity = DisplayDensity.REGULAR,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val useDynamicColor =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !LocalInspectionMode.current
    val colors =
        when {
            useDynamicColor && darkTheme -> dynamicDarkColorScheme(context)
            useDynamicColor -> dynamicLightColorScheme(context)
            darkTheme -> DarkColors
            else -> LightColors
        }.withSettingsSurfaces()
    val deviceDensity = LocalDensity.current
    val density =
        Density(
            density = deviceDensity.density * displayDensity.scale(),
            fontScale = deviceDensity.fontScale * fontSize.scale(),
        )
    CompositionLocalProvider(LocalDensity provides density) {
        MaterialTheme(
            colorScheme = colors,
            typography = MailTypography,
            content = content,
        )
    }
}

/**
 * Applies the dynamic palette the way the Android Settings app does: screens sit on
 * surfaceContainer and cards sit on surfaceBright, one tonal step lighter. Stock M3
 * role usage (surface background, surfaceContainerLow cards) reads nearly black on
 * Pixel palettes and does not match the rest of the system UI.
 */
private fun ColorScheme.withSettingsSurfaces(): ColorScheme = copy(
    background = surfaceContainer,
    surface = surfaceContainer,
    surfaceContainerLow = surfaceBright,
)

private fun FontSize.scale(): Float = when (this) {
    FontSize.SMALL -> SMALL_FONT_SCALE
    FontSize.MEDIUM -> DEFAULT_SCALE
    FontSize.LARGE -> LARGE_FONT_SCALE
}

private fun DisplayDensity.scale(): Float = when (this) {
    DisplayDensity.EXTRA_COMPACT -> EXTRA_COMPACT_DENSITY_SCALE
    DisplayDensity.COMPACT -> COMPACT_DENSITY_SCALE
    DisplayDensity.REGULAR -> DEFAULT_SCALE
    DisplayDensity.COMFORTABLE -> COMFORTABLE_DENSITY_SCALE
}

private const val SMALL_FONT_SCALE = 0.9f
private const val LARGE_FONT_SCALE = 1.15f
private const val EXTRA_COMPACT_DENSITY_SCALE = 0.9f
private const val COMPACT_DENSITY_SCALE = 0.95f
private const val COMFORTABLE_DENSITY_SCALE = 1.08f
private const val DEFAULT_SCALE = 1f
