package dev.kosslan.mail.feature.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.kosslan.mail.core.model.AccountSummary
import dev.kosslan.mail.core.model.MAX_ACCOUNTS
import dev.kosslan.mail.core.ui.R as CoreUiR

/** Hosts the connected-account list with add and remove actions. */
@Composable
public fun AccountsSettingsRoute(
    onBack: () -> Unit,
    onAddAccount: () -> Unit,
    viewModel: AccountsSettingsViewModel = hiltViewModel(),
) {
    BackHandler(onBack = onBack)
    val state by viewModel.state.collectAsStateWithLifecycle()
    AccountsSettingsScreen(
        state = state,
        onBack = onBack,
        onAddAccount = onAddAccount,
        onRemoveAccount = viewModel::removeAccount,
        onDismissError = viewModel::dismissError,
    )
}

@Composable
internal fun AccountsSettingsScreen(
    state: AccountsSettingsUiState,
    onBack: () -> Unit,
    onAddAccount: () -> Unit,
    onRemoveAccount: (String) -> Unit,
    onDismissError: () -> Unit,
) {
    var pendingRemoval by remember { mutableStateOf<AccountSummary?>(null) }
    PreferencePaneScaffold(
        titleResource = R.string.settings_accounts,
        onBack = onBack,
        hasError = state.hasError,
        onDismissError = onDismissError,
    ) {
        PreferenceSection(stringResource(R.string.settings_accounts_section)) {
            state.registry.accounts.forEach { account ->
                AccountRow(account = account, onRemove = { pendingRemoval = account })
            }
            AddAccountRow(
                enabled = state.registry.accounts.size < MAX_ACCOUNTS,
                onClick = onAddAccount,
            )
        }
    }
    pendingRemoval?.let { account ->
        RemoveAccountDialog(
            account = account,
            onConfirm = {
                pendingRemoval = null
                onRemoveAccount(account.id)
            },
            onDismiss = { pendingRemoval = null },
        )
    }
}

@Composable
private fun AccountRow(
    account: AccountSummary,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ListItem(
        headlineContent = { Text(account.displayName.ifBlank { account.email }) },
        modifier = modifier,
        supportingContent = {
            Text(
                if (account.isConnected) {
                    account.email
                } else {
                    stringResource(R.string.settings_account_disconnected, account.email)
                },
            )
        },
        leadingContent = {
            Icon(
                painter = painterResource(CoreUiR.drawable.ic_app_person),
                contentDescription = null,
            )
        },
        trailingContent = {
            IconButton(onClick = onRemove) {
                Icon(
                    painter = painterResource(CoreUiR.drawable.ic_app_delete),
                    contentDescription = stringResource(R.string.settings_remove_account),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

@Composable
private fun AddAccountRow(enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    ListItem(
        headlineContent = { Text(stringResource(R.string.settings_add_account)) },
        modifier =
            modifier
                .clickable(enabled = enabled, onClick = onClick)
                .alpha(if (enabled) 1f else DISABLED_ROW_ALPHA),
        supportingContent = {
            if (!enabled) {
                Text(stringResource(R.string.settings_add_account_limit))
            }
        },
        leadingContent = {
            Icon(
                painter = painterResource(CoreUiR.drawable.ic_app_add),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

@Composable
private fun RemoveAccountDialog(
    account: AccountSummary,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_remove_account_title)) },
        text = { Text(stringResource(R.string.settings_remove_account_message, account.email)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.settings_remove_account))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_cancel))
            }
        },
    )
}

private const val DISABLED_ROW_ALPHA = 0.5f
