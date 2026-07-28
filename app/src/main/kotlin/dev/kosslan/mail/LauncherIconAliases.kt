package dev.kosslan.mail

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import dev.kosslan.mail.core.model.AppIcon

/**
 * Points the launcher entry at the artwork chosen in settings.
 *
 * Android can toggle an `activity-alias` but never the activity itself, so every icon ships as
 * its own alias in the manifest and exactly one of them stays enabled.
 */
internal object LauncherIconAliases {
    fun apply(context: Context, icon: AppIcon) {
        // Enable before disabling: a moment with no enabled LAUNCHER component drops the app
        // off the home screen, and several launchers only notice it is back after a reboot.
        context.setAliasEnabled(icon, enabled = true)
        AppIcon.entries.filterNot { it == icon }.forEach { unused ->
            context.setAliasEnabled(unused, enabled = false)
        }
    }

    private fun Context.setAliasEnabled(icon: AppIcon, enabled: Boolean) {
        packageManager.setComponentEnabledSetting(
            ComponentName(this, aliasClassName(icon)),
            if (enabled) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            },
            // Killing the process would tear down the settings screen mid-tap.
            PackageManager.DONT_KILL_APP,
        )
    }

    // Alias class names resolve against the manifest namespace, which the debug build type does
    // not share with its applicationId, so they cannot be derived from the running package name.
    private fun aliasClassName(icon: AppIcon): String = when (icon) {
        AppIcon.ORANGE -> "dev.kosslan.mail.LauncherOrange"
        AppIcon.WHITE -> "dev.kosslan.mail.LauncherWhite"
    }
}
