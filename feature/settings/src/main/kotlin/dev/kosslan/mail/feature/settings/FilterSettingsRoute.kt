package dev.kosslan.mail.feature.settings

import androidx.activity.compose.BackHandler
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** Hosts one account's Sieve and vacation editors. */
@Composable
public fun FilterSettingsRoute(
    accountId: String,
    onBack: () -> Unit,
    viewModel: FilterSettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val filtersSaved = stringResource(R.string.filters_saved)
    val vacationSaved = stringResource(R.string.vacation_saved)

    BackHandler(onBack = onBack)
    LaunchedEffect(accountId) {
        viewModel.onAction(FilterSettingsAction.AccountChanged(accountId))
    }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            snackbarHostState.showSnackbar(
                when (effect) {
                    FilterSettingsEffect.FILTERS_SAVED -> filtersSaved
                    FilterSettingsEffect.VACATION_SAVED -> vacationSaved
                },
            )
        }
    }
    FilterSettingsScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onAction = viewModel::onAction,
    )
}
