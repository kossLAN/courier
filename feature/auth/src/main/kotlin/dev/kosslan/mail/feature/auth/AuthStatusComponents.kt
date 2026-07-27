package dev.kosslan.mail.feature.auth

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.model.AccountSummary

@Composable
internal fun ConnectingIndicator(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(modifier = Modifier.width(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(stringResource(R.string.auth_connecting))
    }
}

@Composable
internal fun ConnectedAccountCard(account: AccountSummary, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.auth_connected_title),
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.titleLarge,
            )
            Text(stringResource(R.string.auth_connected_account, account.email))
        }
    }
}

@Composable
internal fun ErrorBanner(
    error: AuthError,
    onAction: (AuthAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(stringResource(error.messageResource()))
            Spacer(Modifier.height(4.dp))
            TextButton(onClick = { onAction(AuthAction.DismissError) }) {
                Text(stringResource(R.string.auth_dismiss_error))
            }
        }
    }
}

@StringRes
private fun AuthError.messageResource(): Int = when (this) {
    AuthError.REQUIRED_FIELDS -> R.string.auth_error_required_fields
    AuthError.INVALID_SERVER -> R.string.auth_error_invalid_server
    AuthError.INVALID_QR -> R.string.auth_error_unrecognized_qr
    AuthError.HANDOFF_FAILED -> R.string.auth_error_handoff_failed
    AuthError.PAIRING_FAILED -> R.string.auth_error_pairing_failed
    AuthError.AUTHENTICATION -> R.string.auth_error_authentication
    AuthError.NETWORK -> R.string.auth_error_network
    AuthError.RATE_LIMITED -> R.string.auth_error_rate_limited
    AuthError.ACCOUNT_LIMIT -> R.string.auth_error_too_many_accounts
    AuthError.SERVER -> R.string.auth_error_server
    AuthError.STORAGE -> R.string.auth_error_storage
}
