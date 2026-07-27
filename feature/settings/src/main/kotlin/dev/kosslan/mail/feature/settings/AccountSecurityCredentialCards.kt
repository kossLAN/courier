package dev.kosslan.mail.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.data.security.SecurityCredential
import dev.kosslan.mail.core.data.security.SecurityCredentialKind

@Composable
internal fun TotpCard(
    state: AccountSecurityUiState,
    onOpenAuthenticator: (String) -> Unit,
    onAction: (AccountSecurityAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.security_totp),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text =
                    stringResource(
                        if (state.totpEnabled) {
                            R.string.security_totp_enabled
                        } else {
                            R.string.security_totp_disabled
                        },
                    ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (state.totpEnabled) {
                DisableTotpControls(state, onAction)
            } else {
                EnableTotpControls(state, onOpenAuthenticator, onAction)
            }
        }
    }
}

@Composable
private fun EnableTotpControls(
    state: AccountSecurityUiState,
    onOpenAuthenticator: (String) -> Unit,
    onAction: (AccountSecurityAction) -> Unit,
) {
    val enrollment = state.totpEnrollment
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (enrollment == null) {
            Button(
                onClick = { onAction(AccountSecurityAction.StartTotpEnrollment) },
                enabled = !state.isBusy,
            ) {
                Text(stringResource(R.string.security_totp_start))
            }
        } else {
            Text(stringResource(R.string.security_totp_scan_description))
            SelectionContainer {
                Text(
                    text = enrollment.formattedSecret,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Button(
                onClick = { onOpenAuthenticator(enrollment.url) },
                enabled = !state.isBusy,
            ) {
                Text(stringResource(R.string.security_totp_open_app))
            }
            PasswordField(
                value = state.currentPassword,
                label = stringResource(R.string.security_current_password),
                enabled = !state.isBusy,
                onValueChange = {
                    onAction(AccountSecurityAction.CurrentPasswordChanged(it))
                },
            )
            OutlinedTextField(
                value = state.totpCode,
                onValueChange = { onAction(AccountSecurityAction.TotpCodeChanged(it)) },
                label = { Text(stringResource(R.string.security_totp_code)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                enabled = !state.isBusy,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            )
            Button(
                onClick = { onAction(AccountSecurityAction.EnableTotp) },
                enabled = !state.isBusy,
            ) {
                Text(stringResource(R.string.security_totp_enable))
            }
        }
    }
}

@Composable
private fun DisableTotpControls(
    state: AccountSecurityUiState,
    onAction: (AccountSecurityAction) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PasswordField(
            value = state.currentPassword,
            label = stringResource(R.string.security_current_password),
            enabled = !state.isBusy,
            onValueChange = { onAction(AccountSecurityAction.CurrentPasswordChanged(it)) },
        )
        Button(
            onClick = { onAction(AccountSecurityAction.DisableTotp) },
            enabled = !state.isBusy,
        ) {
            Text(stringResource(R.string.security_totp_disable))
        }
    }
}

@Composable
internal fun CredentialCreatorCard(
    state: AccountSecurityUiState,
    onAction: (AccountSecurityAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.security_new_credential),
                style = MaterialTheme.typography.titleMedium,
            )
            CredentialFields(state, onAction)
            CredentialCreateButtons(state.isBusy, onAction)
        }
    }
}

@Composable
private fun CredentialFields(
    state: AccountSecurityUiState,
    onAction: (AccountSecurityAction) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = state.credentialDescription,
            onValueChange = {
                onAction(AccountSecurityAction.CredentialDescriptionChanged(it))
            },
            label = { Text(stringResource(R.string.security_credential_name)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = !state.isBusy,
        )
        OutlinedTextField(
            value = state.credentialExpiresAt,
            onValueChange = {
                onAction(AccountSecurityAction.CredentialExpiresAtChanged(it))
            },
            label = { Text(stringResource(R.string.security_credential_expiry)) },
            supportingText = {
                Text(stringResource(R.string.security_credential_expiry_hint))
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = !state.isBusy,
        )
        OutlinedTextField(
            value = state.credentialAllowedIps,
            onValueChange = {
                onAction(AccountSecurityAction.CredentialAllowedIpsChanged(it))
            },
            label = { Text(stringResource(R.string.security_allowed_ips)) },
            supportingText = {
                Text(stringResource(R.string.security_allowed_ips_hint))
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !state.isBusy,
        )
    }
}

@Composable
private fun CredentialCreateButtons(isBusy: Boolean, onAction: (AccountSecurityAction) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CredentialCreateButton(
            label = stringResource(R.string.security_create_app_password),
            kind = SecurityCredentialKind.APP_PASSWORD,
            isBusy = isBusy,
            onAction = onAction,
        )
        CredentialCreateButton(
            label = stringResource(R.string.security_create_api_key),
            kind = SecurityCredentialKind.API_KEY,
            isBusy = isBusy,
            onAction = onAction,
        )
    }
}

@Composable
private fun CredentialCreateButton(
    label: String,
    kind: SecurityCredentialKind,
    isBusy: Boolean,
    onAction: (AccountSecurityAction) -> Unit,
) {
    Button(
        onClick = { onAction(AccountSecurityAction.CreateCredential(kind)) },
        modifier = Modifier.fillMaxWidth(),
        enabled = !isBusy,
    ) {
        Text(label)
    }
}

@Composable
internal fun CredentialListCard(
    title: String,
    emptyText: String,
    credentials: List<SecurityCredential>,
    kind: SecurityCredentialKind,
    isBusy: Boolean,
    onAction: (AccountSecurityAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (credentials.isEmpty()) {
                Text(emptyText, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            credentials.forEachIndexed { index, credential ->
                if (index > 0) HorizontalDivider()
                CredentialRow(credential, kind, isBusy, onAction)
            }
        }
    }
}

@Composable
private fun CredentialRow(
    credential: SecurityCredential,
    kind: SecurityCredentialKind,
    isBusy: Boolean,
    onAction: (AccountSecurityAction) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(credential.description, style = MaterialTheme.typography.titleSmall)
            credential.createdAt?.let {
                Text(
                    stringResource(R.string.security_created_at, it),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            credential.expiresAt?.let {
                Text(
                    stringResource(R.string.security_expires_at, it),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (credential.allowedIps.isNotEmpty()) {
                Text(
                    stringResource(
                        R.string.security_allowed_ips_value,
                        credential.allowedIps.joinToString(),
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        TextButton(
            onClick = {
                onAction(
                    AccountSecurityAction.RequestCredentialRemoval(kind, credential.id),
                )
            },
            enabled = !isBusy,
        ) {
            Text(stringResource(R.string.security_revoke))
        }
    }
}
