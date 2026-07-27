package dev.kosslan.mail.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.kosslan.mail.core.model.AppSettings
import dev.kosslan.mail.core.model.ExternalContentPolicy

@Composable
internal fun ContentSendersSettingsPane(
    settings: AppSettings,
    onBack: () -> Unit,
    onApply: (SettingsMutation) -> Unit,
    hasError: Boolean = false,
    onDismissError: () -> Unit = {},
) {
    PreferencePaneScaffold(
        titleResource = R.string.settings_content_senders,
        onBack = onBack,
        hasError = hasError,
        onDismissError = onDismissError,
    ) {
        RemoteContentSettings(settings, onApply)
        SenderDisplaySettings(settings, onApply)
    }
}

@Composable
private fun RemoteContentSettings(settings: AppSettings, onApply: (SettingsMutation) -> Unit) {
    val current = settings.privacy
    PreferenceSection(stringResource(R.string.settings_section_remote_content)) {
        val policies = ExternalContentPolicy.entries
        PreferenceChoice(
            title = stringResource(R.string.settings_external_content),
            options =
                listOf(
                    stringResource(R.string.settings_content_allow),
                    stringResource(R.string.settings_content_block),
                    stringResource(R.string.settings_content_ask),
                ),
            selectedIndex = policies.indexOf(current.externalContentPolicy),
            onSelect = { index ->
                onApply(
                    SettingsMutation.Privacy(
                        current.copy(externalContentPolicy = policies[index]),
                    ),
                )
            },
        )
        PreferenceSwitch(
            label = stringResource(R.string.settings_trust_contacts),
            checked = current.trustAddressBookSenders,
            onCheckedChange = { enabled ->
                onApply(
                    SettingsMutation.Privacy(current.copy(trustAddressBookSenders = enabled)),
                )
            },
        )
        PreferenceTextField(
            label = stringResource(R.string.settings_trusted_senders),
            value = current.trustedSenders.joinToString(separator = "\n"),
            onValueChange = { value ->
                onApply(
                    SettingsMutation.Privacy(current.copy(trustedSenders = value.toAddressList())),
                )
            },
            supportingText = stringResource(R.string.settings_trusted_senders_description),
            singleLine = false,
        )
    }
}

@Composable
private fun SenderDisplaySettings(settings: AppSettings, onApply: (SettingsMutation) -> Unit) {
    val current = settings.privacy
    PreferenceSection(stringResource(R.string.settings_section_sender_display)) {
        PreferenceSwitch(
            label = stringResource(R.string.settings_sender_favicons),
            checked = current.showSenderFavicons,
            onCheckedChange = { enabled ->
                onApply(SettingsMutation.Privacy(current.copy(showSenderFavicons = enabled)))
            },
        )
        PreferenceSwitch(
            label = stringResource(R.string.settings_hide_inline_attachments),
            checked = current.hideInlineImageAttachments,
            onCheckedChange = { enabled ->
                onApply(
                    SettingsMutation.Privacy(current.copy(hideInlineImageAttachments = enabled)),
                )
            },
        )
    }
}

@Composable
internal fun DownloadsSettingsPane(
    settings: AppSettings,
    onBack: () -> Unit,
    onApply: (SettingsMutation) -> Unit,
    hasError: Boolean = false,
    onDismissError: () -> Unit = {},
) {
    PreferencePaneScaffold(
        titleResource = R.string.settings_downloads,
        onBack = onBack,
        hasError = hasError,
        onDismissError = onDismissError,
    ) {
        OfflineCacheSettings(settings, onApply)
    }
}

@Composable
private fun OfflineCacheSettings(settings: AppSettings, onApply: (SettingsMutation) -> Unit) {
    val current = settings.offlineCache
    PreferenceSection(stringResource(R.string.settings_section_offline_cache)) {
        PreferenceSwitch(
            label = stringResource(R.string.settings_offline_cache),
            checked = current.enabled,
            onCheckedChange = { enabled ->
                onApply(SettingsMutation.OfflineCache(current.copy(enabled = enabled)))
            },
            description = stringResource(R.string.settings_offline_cache_description),
        )
        PreferenceTextField(
            label = stringResource(R.string.settings_offline_days),
            value = current.days.toString(),
            onValueChange = { value ->
                value.toIntOrNull()?.takeIf { it in 1..OFFLINE_DAYS_MAX }?.let { days ->
                    onApply(SettingsMutation.OfflineCache(current.copy(days = days)))
                }
            },
        )
        PreferenceTextField(
            label = stringResource(R.string.settings_offline_megabytes),
            value = current.maxMegabytes.toString(),
            onValueChange = { value ->
                value.toIntOrNull()?.takeIf { it in 1..OFFLINE_MEGABYTES_MAX }?.let { limit ->
                    onApply(
                        SettingsMutation.OfflineCache(current.copy(maxMegabytes = limit)),
                    )
                }
            },
        )
    }
}

private fun String.toAddressList(): List<String> =
    split(',', '\n').map(String::trim).filter(String::isNotBlank).distinct()

private const val OFFLINE_DAYS_MAX = 365
private const val OFFLINE_MEGABYTES_MAX = 10_000
