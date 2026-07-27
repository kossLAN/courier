package dev.kosslan.mail.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp

@Composable
internal fun AuthScreen(
    state: AuthUiState,
    onAction: (AuthAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(modifier = modifier.fillMaxSize()) { innerPadding ->
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            AuthContent(
                state = state,
                onAction = onAction,
                modifier =
                    Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 32.dp),
            )
        }
    }
}

@Composable
private fun AuthContent(
    state: AuthUiState,
    onAction: (AuthAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        AuthHeader()
        state.connectedAccount?.let { ConnectedAccountCard(it) }
        state.error?.let { ErrorBanner(it, onAction) }
        PasswordSignInForm(state, onAction)
        AlternativeSignInActions(state.isLoading, onAction)
        ClientCertificateCard(state, onAction)
        if (state.isLoading) {
            ConnectingIndicator()
        }
    }
}

@Composable
private fun AuthHeader(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.auth_product_name),
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            text = stringResource(R.string.auth_title),
            style = MaterialTheme.typography.headlineLarge,
        )
        Text(
            text = stringResource(R.string.auth_subtitle),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@Composable
private fun PasswordSignInForm(
    state: AuthUiState,
    onAction: (AuthAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = state.serverUrl,
            onValueChange = { onAction(AuthAction.ServerUrlChanged(it)) },
            modifier = Modifier.fillMaxWidth(),
            enabled = !state.isLoading,
            label = { Text(stringResource(R.string.auth_server_url_label)) },
            supportingText = { Text(stringResource(R.string.auth_server_url_supporting)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            singleLine = true,
        )
        OutlinedTextField(
            value = state.username,
            onValueChange = { onAction(AuthAction.UsernameChanged(it)) },
            modifier = Modifier.fillMaxWidth(),
            enabled = !state.isLoading,
            label = { Text(stringResource(R.string.auth_username_label)) },
            keyboardOptions =
                KeyboardOptions(
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Next,
                ),
            singleLine = true,
        )
        PasswordField(state, onAction)
        Button(
            onClick = { onAction(AuthAction.SignInWithPassword) },
            modifier = Modifier.fillMaxWidth(),
            enabled = !state.isLoading,
            contentPadding = PaddingValues(vertical = 14.dp),
        ) {
            Text(stringResource(R.string.auth_sign_in_password))
        }
    }
}

@Composable
private fun PasswordField(
    state: AuthUiState,
    onAction: (AuthAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = state.password,
        onValueChange = { onAction(AuthAction.PasswordChanged(it)) },
        modifier = modifier.fillMaxWidth(),
        enabled = !state.isLoading,
        label = { Text(stringResource(R.string.auth_password_label)) },
        trailingIcon = {
            TextButton(onClick = { onAction(AuthAction.TogglePasswordVisibility) }) {
                Text(
                    stringResource(
                        if (state.isPasswordVisible) {
                            R.string.auth_hide_password
                        } else {
                            R.string.auth_show_password
                        },
                    ),
                )
            }
        },
        visualTransformation =
            if (state.isPasswordVisible) {
                VisualTransformation.None
            } else {
                PasswordVisualTransformation()
            },
        keyboardOptions =
            KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
            ),
        keyboardActions =
            KeyboardActions(
                onDone = { onAction(AuthAction.SignInWithPassword) },
            ),
        singleLine = true,
    )
}

@Composable
private fun AlternativeSignInActions(
    isLoading: Boolean,
    onAction: (AuthAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            HorizontalDivider(modifier = Modifier.weight(1f))
            Text(
                text = stringResource(R.string.auth_alternative_divider),
                modifier = Modifier.padding(horizontal = 12.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            HorizontalDivider(modifier = Modifier.weight(1f))
        }
        OutlinedButton(
            onClick = { onAction(AuthAction.SignInWithWebmail) },
            modifier = Modifier.fillMaxWidth(),
            enabled = !isLoading,
            contentPadding = PaddingValues(vertical = 14.dp),
        ) {
            Text(stringResource(R.string.auth_sign_in_webmail))
        }
        TextButton(
            onClick = { onAction(AuthAction.ScanQrCode) },
            modifier = Modifier.fillMaxWidth(),
            enabled = !isLoading,
        ) {
            Text(stringResource(R.string.auth_scan_qr))
        }
    }
}

@Composable
private fun ClientCertificateCard(
    state: AuthUiState,
    onAction: (AuthAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.auth_client_certificate_title),
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = stringResource(R.string.auth_client_certificate_description),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            state.clientCertificateAlias?.let {
                Text(stringResource(R.string.auth_selected_certificate, it))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = { onAction(AuthAction.ChooseClientCertificate) },
                    enabled = !state.isLoading,
                ) {
                    Text(
                        stringResource(
                            if (state.clientCertificateAlias == null) {
                                R.string.auth_choose_certificate
                            } else {
                                R.string.auth_replace_certificate
                            },
                        ),
                    )
                }
                if (state.clientCertificateAlias != null) {
                    TextButton(
                        onClick = { onAction(AuthAction.ClientCertificateSelected(null)) },
                        enabled = !state.isLoading,
                    ) {
                        Text(stringResource(R.string.auth_remove_certificate))
                    }
                }
            }
        }
    }
}
