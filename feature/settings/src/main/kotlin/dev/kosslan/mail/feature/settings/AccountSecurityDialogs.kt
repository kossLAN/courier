package dev.kosslan.mail.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.data.security.SecurityCredentialKind

@Composable
internal fun CreatedCredentialDialog(
    state: AccountSecurityUiState,
    onAction: (AccountSecurityAction) -> Unit,
) {
    val credential = state.createdCredential ?: return
    AlertDialog(
        onDismissRequest = {
            onAction(AccountSecurityAction.DismissCreatedCredential)
        },
        title = {
            Text(
                stringResource(
                    if (state.createdCredentialKind == SecurityCredentialKind.API_KEY) {
                        R.string.security_api_key_created
                    } else {
                        R.string.security_app_password_created
                    },
                ),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.security_secret_once))
                SelectionContainer {
                    Text(
                        text = credential.secret,
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onAction(AccountSecurityAction.DismissCreatedCredential)
                },
            ) {
                Text(stringResource(R.string.security_done))
            }
        },
    )
}

@Composable
internal fun CredentialRemovalDialog(
    state: AccountSecurityUiState,
    onAction: (AccountSecurityAction) -> Unit,
) {
    if (state.pendingRemovalId == null) return
    AlertDialog(
        onDismissRequest = { onAction(AccountSecurityAction.CancelCredentialRemoval) },
        title = { Text(stringResource(R.string.security_revoke_title)) },
        text = { Text(stringResource(R.string.security_revoke_description)) },
        confirmButton = {
            Button(onClick = { onAction(AccountSecurityAction.ConfirmCredentialRemoval) }) {
                Text(stringResource(R.string.security_revoke))
            }
        },
        dismissButton = {
            TextButton(onClick = { onAction(AccountSecurityAction.CancelCredentialRemoval) }) {
                Text(stringResource(R.string.security_cancel))
            }
        },
    )
}
