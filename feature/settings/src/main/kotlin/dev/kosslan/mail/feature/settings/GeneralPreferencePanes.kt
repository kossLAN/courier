package dev.kosslan.mail.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.model.AppIcon
import dev.kosslan.mail.core.model.AppSettings
import dev.kosslan.mail.core.model.MailboxDrawerWidth
import dev.kosslan.mail.core.model.ThemeMode

@Composable
internal fun GeneralSettingsPane(
    settings: AppSettings,
    onBack: () -> Unit,
    onApply: (SettingsMutation) -> Unit,
    hasError: Boolean = false,
    onDismissError: () -> Unit = {},
    onLanguageChange: (String?) -> Unit = {},
) {
    val current = settings.general
    PreferencePaneScaffold(
        titleResource = R.string.settings_general,
        onBack = onBack,
        hasError = hasError,
        onDismissError = onDismissError,
    ) {
        PreferenceSection(stringResource(R.string.settings_section_language)) {
            LanguageChoice(current.languageTag, onLanguageChange)
        }
        PreferenceSection(stringResource(R.string.settings_section_unified_inbox)) {
            PreferenceSwitch(
                label = stringResource(R.string.settings_include_group_inbox),
                checked = current.includeGroupInUnifiedInbox,
                onCheckedChange = { enabled ->
                    onApply(
                        SettingsMutation.General(
                            current.copy(includeGroupInUnifiedInbox = enabled),
                        ),
                    )
                },
                description = stringResource(R.string.settings_include_group_inbox_description),
            )
        }
    }
}

@Composable
private fun LanguageChoice(selectedTag: String?, onLanguageChange: (String?) -> Unit) {
    val options =
        listOf(
            null to stringResource(R.string.settings_language_system),
            "en" to stringResource(R.string.settings_language_english),
            "cs" to stringResource(R.string.settings_language_czech),
            "de" to stringResource(R.string.settings_language_german),
            "es" to stringResource(R.string.settings_language_spanish),
            "fr" to stringResource(R.string.settings_language_french),
            "it" to stringResource(R.string.settings_language_italian),
            "ja" to stringResource(R.string.settings_language_japanese),
            "ko" to stringResource(R.string.settings_language_korean),
            "lv" to stringResource(R.string.settings_language_latvian),
            "nl" to stringResource(R.string.settings_language_dutch),
            "pl" to stringResource(R.string.settings_language_polish),
            "pt" to stringResource(R.string.settings_language_portuguese),
            "ru" to stringResource(R.string.settings_language_russian),
            "uk" to stringResource(R.string.settings_language_ukrainian),
            "zh-CN" to stringResource(R.string.settings_language_chinese),
        )
    PreferenceChoice(
        title = stringResource(R.string.settings_language),
        options = options.map { it.second },
        selectedIndex = options.indexOfFirst { it.first == selectedTag }.coerceAtLeast(0),
        onSelect = { index -> onLanguageChange(options[index].first) },
    )
}

@Composable
internal fun AppearanceSettingsPane(
    settings: AppSettings,
    onBack: () -> Unit,
    onApply: (SettingsMutation) -> Unit,
    hasError: Boolean = false,
    onDismissError: () -> Unit = {},
    onAppIconChange: (AppIcon) -> Unit = {},
) {
    val current = settings.appearance
    PreferencePaneScaffold(
        titleResource = R.string.settings_appearance,
        onBack = onBack,
        hasError = hasError,
        onDismissError = onDismissError,
    ) {
        PreferenceSection(stringResource(R.string.settings_section_color)) {
            val themes = ThemeMode.entries
            PreferenceChoice(
                title = stringResource(R.string.settings_theme),
                options =
                    listOf(
                        stringResource(R.string.settings_theme_light),
                        stringResource(R.string.settings_theme_dark),
                        stringResource(R.string.settings_theme_system),
                    ),
                selectedIndex = themes.indexOf(current.theme),
                onSelect = { index ->
                    onApply(SettingsMutation.Appearance(current.copy(theme = themes[index])))
                },
            )
            PreferenceSwitch(
                label = stringResource(R.string.settings_email_always_light),
                checked = current.emailAlwaysLightMode,
                onCheckedChange = { enabled ->
                    onApply(
                        SettingsMutation.Appearance(current.copy(emailAlwaysLightMode = enabled)),
                    )
                },
            )
        }
        PreferenceSection(stringResource(R.string.settings_section_app_icon)) {
            AppIconChoice(current.appIcon, onAppIconChange)
        }
        PreferenceSection(stringResource(R.string.settings_section_mailbox_drawer)) {
            val widths = MailboxDrawerWidth.entries
            PreferenceChoice(
                title = stringResource(R.string.settings_drawer_width),
                options =
                    listOf(
                        stringResource(R.string.settings_drawer_width_partial),
                        stringResource(R.string.settings_drawer_width_full),
                    ),
                selectedIndex = widths.indexOf(current.mailboxDrawerWidth),
                onSelect = { index ->
                    onApply(
                        SettingsMutation.Appearance(
                            current.copy(mailboxDrawerWidth = widths[index]),
                        ),
                    )
                },
            )
        }
    }
}

@Composable
private fun AppIconChoice(selected: AppIcon, onAppIconChange: (AppIcon) -> Unit) {
    val icons = AppIcon.entries
    PreferenceChoice(
        title = stringResource(R.string.settings_app_icon_background),
        options =
            listOf(
                stringResource(R.string.settings_app_icon_orange),
                stringResource(R.string.settings_app_icon_white),
            ),
        selectedIndex = icons.indexOf(selected),
        onSelect = { index -> onAppIconChange(icons[index]) },
    )
}

/**
 * [systemNotificationsEnabled] is hoisted because the in-app switch is powerless
 * while Android blocks the app's notifications, and nothing else in settings can
 * explain the silence to the user.
 */
@Composable
internal fun NotificationSettingsPane(
    settings: AppSettings,
    onBack: () -> Unit,
    onApply: (SettingsMutation) -> Unit,
    hasError: Boolean = false,
    onDismissError: () -> Unit = {},
    systemNotificationsEnabled: Boolean = true,
    onOpenSystemSettings: () -> Unit = {},
) {
    val current = settings.notifications
    PreferencePaneScaffold(
        titleResource = R.string.settings_notifications,
        onBack = onBack,
        hasError = hasError,
        onDismissError = onDismissError,
    ) {
        if (!systemNotificationsEnabled) {
            PreferenceSection(
                stringResource(R.string.settings_section_system_notifications),
            ) {
                BlockedNotificationRow(onOpenSystemSettings)
            }
        }
        PreferenceSection(stringResource(R.string.settings_section_mail)) {
            PreferenceSwitch(
                label = stringResource(R.string.settings_email_notifications),
                checked = current.emailEnabled,
                onCheckedChange = { enabled ->
                    onApply(
                        SettingsMutation.Notifications(current.copy(emailEnabled = enabled)),
                    )
                },
            )
        }
    }
}

@Composable
private fun BlockedNotificationRow(onOpenSystemSettings: () -> Unit) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenSystemSettings)
                .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_notifications_blocked),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            text = stringResource(R.string.settings_notifications_blocked_description),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
