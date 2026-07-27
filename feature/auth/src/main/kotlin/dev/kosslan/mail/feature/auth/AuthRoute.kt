package dev.kosslan.mail.feature.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.security.KeyChain
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions

/**
 * Hosts the sign-in screen and its Android browser, camera, and KeyChain effects.
 *
 * @param callbackUrl verified only after matching the pending single-use state
 * @param onCallbackConsume called as soon as callback material leaves the Activity intent
 * @param onAccountConnect called once when a sign-in completes during this composition
 * @param viewModel route-level authentication state holder
 */
@Composable
public fun AuthRoute(
    callbackUrl: String?,
    onCallbackConsume: () -> Unit,
    onAccountConnect: (String) -> Unit = {},
    viewModel: AuthViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val initialAccountId = remember { state.connectedAccount?.id }
    val currentOnAccountConnect by rememberUpdatedState(onAccountConnect)
    LaunchedEffect(state.connectedAccount) {
        val connectedId = state.connectedAccount?.id
        if (connectedId != null && connectedId != initialAccountId) {
            currentOnAccountConnect(connectedId)
        }
    }
    val context = LocalContext.current
    val scannerPrompt = stringResource(R.string.auth_qr_scanner_prompt)
    val currentOnCallbackConsume by rememberUpdatedState(onCallbackConsume)
    val scanner =
        rememberLauncherForActivityResult(ScanContract()) { result ->
            result.contents?.let {
                viewModel.onAction(AuthAction.QrScanned(it))
            }
        }

    LaunchedEffect(callbackUrl) {
        callbackUrl?.let {
            currentOnCallbackConsume()
            viewModel.onAction(AuthAction.WebmailCallback(it))
        }
    }
    LaunchedEffect(viewModel, context, scannerPrompt) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is AuthEffect.OpenWebmail -> openWebmail(context, effect.url)

                AuthEffect.ScanQrCode -> scanner.launch(scanOptions(scannerPrompt))

                is AuthEffect.ChooseClientCertificate ->
                    chooseClientCertificate(context, effect.currentAlias, viewModel)
            }
        }
    }
    AuthScreen(state = state, onAction = viewModel::onAction)
}

private fun openWebmail(context: Context, url: String) {
    CustomTabsIntent
        .Builder()
        .setShowTitle(true)
        .build()
        .launchUrl(context, url.toUri())
}

private fun scanOptions(prompt: String): ScanOptions = ScanOptions()
    .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
    .setPrompt(prompt)
    .setBeepEnabled(false)
    .setOrientationLocked(false)

private fun chooseClientCertificate(
    context: Context,
    currentAlias: String?,
    viewModel: AuthViewModel,
) {
    val activity = context.findActivity()
    if (activity == null) {
        viewModel.onAction(AuthAction.ClientCertificateSelected(null))
    } else {
        KeyChain.choosePrivateKeyAlias(
            activity,
            { alias ->
                activity.runOnUiThread {
                    viewModel.onAction(AuthAction.ClientCertificateSelected(alias))
                }
            },
            null,
            null,
            null,
            -1,
            currentAlias,
        )
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) {
            return current
        }
        current = current.baseContext
    }
    return current as? Activity
}
