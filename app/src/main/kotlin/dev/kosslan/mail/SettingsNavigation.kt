package dev.kosslan.mail

import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import dev.kosslan.mail.feature.settings.SettingsRoute
import kotlinx.serialization.Serializable

@Serializable
internal data object SettingsGraph

@Serializable
internal data object SettingsDestination

internal fun NavGraphBuilder.settingsGraph(
    navController: NavHostController,
    accountId: String,
    onAddAccount: () -> Unit,
) {
    navigation<SettingsGraph>(startDestination = SettingsDestination) {
        composable<SettingsDestination> {
            val context = LocalContext.current
            SettingsRoute(
                accountId = accountId,
                onBack = navController::popBackStack,
                onAddAccount = onAddAccount,
                onAppIconChange = { icon -> LauncherIconAliases.apply(context, icon) },
            )
        }
    }
}
