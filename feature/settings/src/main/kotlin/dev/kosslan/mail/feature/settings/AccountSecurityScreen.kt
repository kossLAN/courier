package dev.kosslan.mail.feature.settings

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.data.security.SecurityCredential
import dev.kosslan.mail.core.data.security.SecurityEncryption
import dev.kosslan.mail.core.ui.MailTheme

@Composable
internal fun AccountSecurityScreen(
    state: AccountSecurityUiState,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onOpenAuthenticator: (String) -> Unit,
    onAction: (AccountSecurityAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = { AccountSecurityTopBar(onBack) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (!state.isSupported) {
                item { UnsupportedSecurityCard() }
                return@LazyColumn
            }
            if (state.isLoading) {
                item { SecurityLoading() }
                return@LazyColumn
            }
            state.error?.let { error ->
                item { SecurityErrorCard(error, onAction) }
            }
            item { AccountSummaryCard(state, onAction) }
            if (state.isPasswordAuthentication) {
                item { PasswordCard(state, onAction) }
            }
            item { TotpCard(state, onOpenAuthenticator, onAction) }
            item { CredentialCreatorCard(state, onAction) }
            item {
                CredentialListCard(
                    title = stringResource(R.string.security_app_passwords),
                    emptyText = stringResource(R.string.security_no_app_passwords),
                    credentials = state.appPasswords,
                    kind = dev.kosslan.mail.core.data.security.SecurityCredentialKind.APP_PASSWORD,
                    isBusy = state.isBusy,
                    onAction = onAction,
                )
            }
            item {
                CredentialListCard(
                    title = stringResource(R.string.security_api_keys),
                    emptyText = stringResource(R.string.security_no_api_keys),
                    credentials = state.apiKeys,
                    kind = dev.kosslan.mail.core.data.security.SecurityCredentialKind.API_KEY,
                    isBusy = state.isBusy,
                    onAction = onAction,
                )
            }
        }
    }
    CreatedCredentialDialog(state, onAction)
    CredentialRemovalDialog(state, onAction)
}

@Composable
private fun AccountSecurityTopBar(onBack: () -> Unit) {
    SettingsTopBar(R.string.security_title, onBack)
}

@Composable
private fun UnsupportedSecurityCard(modifier: Modifier = Modifier) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.security_unavailable),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(R.string.security_unavailable_description),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SecurityLoading(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().padding(24.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator()
    }
}

@Composable
private fun SecurityErrorCard(
    error: AccountSecurityError,
    onAction: (AccountSecurityAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(error.messageResource()),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { onAction(AccountSecurityAction.DismissError) }) {
                Text(stringResource(R.string.dismiss))
            }
        }
    }
}

@Composable
private fun AccountSummaryCard(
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
                text = stringResource(R.string.security_account),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(state.username, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                stringResource(
                    R.string.security_encryption,
                    stringResource(state.encryption.labelResource()),
                ),
            )
            HorizontalDivider()
            OutlinedTextField(
                value = state.displayName,
                onValueChange = {
                    onAction(AccountSecurityAction.DisplayNameChanged(it))
                },
                label = { Text(stringResource(R.string.security_display_name)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                enabled = !state.isBusy,
            )
            Button(
                onClick = { onAction(AccountSecurityAction.SaveDisplayName) },
                enabled = !state.isBusy && state.displayName.isNotBlank(),
            ) {
                Text(stringResource(R.string.security_save_display_name))
            }
        }
    }
}

@Composable
private fun PasswordCard(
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
                text = stringResource(R.string.security_change_password),
                style = MaterialTheme.typography.titleMedium,
            )
            PasswordField(
                value = state.currentPassword,
                label = stringResource(R.string.security_current_password),
                enabled = !state.isBusy,
                onValueChange = {
                    onAction(AccountSecurityAction.CurrentPasswordChanged(it))
                },
            )
            PasswordField(
                value = state.newPassword,
                label = stringResource(R.string.security_new_password),
                enabled = !state.isBusy,
                onValueChange = { onAction(AccountSecurityAction.NewPasswordChanged(it)) },
            )
            PasswordField(
                value = state.confirmPassword,
                label = stringResource(R.string.security_confirm_password),
                enabled = !state.isBusy,
                onValueChange = {
                    onAction(AccountSecurityAction.ConfirmPasswordChanged(it))
                },
            )
            Button(
                onClick = { onAction(AccountSecurityAction.ChangePassword) },
                enabled = !state.isBusy,
            ) {
                Text(stringResource(R.string.security_change_password))
            }
        }
    }
}

@Composable
internal fun PasswordField(
    value: String,
    label: String,
    enabled: Boolean,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
    )
}

@Preview(name = "Account security light", showBackground = true)
@Preview(
    name = "Account security dark",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun AccountSecurityScreenPreview() {
    MailTheme {
        AccountSecurityScreen(
            state =
                AccountSecurityUiState(
                    username = "ada@example.com",
                    isPasswordAuthentication = true,
                    displayName = "Ada Lovelace",
                    encryption = SecurityEncryption.AES_256,
                    appPasswords =
                        listOf(
                            SecurityCredential(
                                id = "phone",
                                description = "Android phone",
                                createdAt = "2026-07-01T12:00:00Z",
                                expiresAt = null,
                                allowedIps = emptyList(),
                            ),
                        ),
                ),
            snackbarHostState = SnackbarHostState(),
            onBack = {},
            onOpenAuthenticator = {},
            onAction = {},
        )
    }
}
