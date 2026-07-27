package dev.kosslan.mail

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import dev.kosslan.mail.feature.calendar.CalendarRoute
import dev.kosslan.mail.feature.contacts.ContactsRoute
import kotlinx.serialization.Serializable

@Serializable
internal data object CalendarDestination

@Serializable
internal data object ContactsDestination

internal fun NavGraphBuilder.appFeatureDestinations(
    navController: NavHostController,
    accountId: String,
) {
    composable<CalendarDestination> {
        CalendarRoute(accountId = accountId, onBack = navController::popBackStack)
    }
    composable<ContactsDestination> {
        ContactsRoute(accountId = accountId, onBack = navController::popBackStack)
    }
}
