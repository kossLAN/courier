package dev.kosslan.mail.feature.settings

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch

/** Hosts one account's capability-gated Stalwart security settings. */
@Composable
public fun AccountSecurityRoute(
    accountId: String,
    onBack: () -> Unit,
    viewModel: AccountSecurityViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val passwordChanged = stringResource(R.string.security_password_changed)
    val displayNameChanged = stringResource(R.string.security_display_name_changed)
    val totpChanged = stringResource(R.string.security_totp_changed)
    val credentialRemoved = stringResource(R.string.security_credential_removed)
    val noAuthenticator = stringResource(R.string.security_no_authenticator)

    BackHandler(onBack = onBack)
    LaunchedEffect(accountId) {
        viewModel.onAction(AccountSecurityAction.AccountChanged(accountId))
    }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            snackbarHostState.showSnackbar(
                when (effect) {
                    AccountSecurityEffect.PASSWORD_CHANGED -> passwordChanged
                    AccountSecurityEffect.DISPLAY_NAME_CHANGED -> displayNameChanged
                    AccountSecurityEffect.TOTP_CHANGED -> totpChanged
                    AccountSecurityEffect.CREDENTIAL_REMOVED -> credentialRemoved
                },
            )
        }
    }
    AccountSecurityScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onOpenAuthenticator = { url ->
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
            }.onFailure {
                scope.launch { snackbarHostState.showSnackbar(noAuthenticator) }
            }
        },
        onAction = viewModel::onAction,
    )
}
