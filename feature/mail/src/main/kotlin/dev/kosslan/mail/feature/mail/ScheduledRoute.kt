package dev.kosslan.mail.feature.mail

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
internal fun ScheduledRoute(
    accountId: String,
    onBack: () -> Unit,
    viewModel: ScheduledViewModel = hiltViewModel(),
) {
    val state = viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(accountId) {
        viewModel.onAction(ScheduledAction.Start(accountId))
    }
    BackHandler(onBack = onBack)
    ScheduledScreen(
        state = state.value,
        onAction = viewModel::onAction,
        onBack = onBack,
    )
}
