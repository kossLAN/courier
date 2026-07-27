package dev.kosslan.mail.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import dev.kosslan.mail.core.model.AppSettings
import dev.kosslan.mail.core.model.DeleteAction

@Composable
internal fun ReadingSettingsPane(
    settings: AppSettings,
    onBack: () -> Unit,
    onApply: (SettingsMutation) -> Unit,
    hasError: Boolean = false,
    onDismissError: () -> Unit = {},
) {
    PreferencePaneScaffold(
        titleResource = R.string.settings_reading,
        onBack = onBack,
        hasError = hasError,
        onDismissError = onDismissError,
    ) {
        ReadStateSettings(settings, onApply)
        DeleteSettings(settings, onApply)
    }
}

@Composable
private fun ReadStateSettings(settings: AppSettings, onApply: (SettingsMutation) -> Unit) {
    val current = settings.reading
    PreferenceSection(stringResource(R.string.settings_section_read_state)) {
        PreferenceChoice(
            title = stringResource(R.string.settings_mark_read_delay),
            options =
                listOf(
                    stringResource(R.string.settings_immediately),
                    pluralStringResource(R.plurals.settings_seconds, 1, 1),
                    pluralStringResource(
                        R.plurals.settings_seconds,
                        READ_DELAY_THREE,
                        READ_DELAY_THREE,
                    ),
                    pluralStringResource(
                        R.plurals.settings_seconds,
                        READ_DELAY_FIVE,
                        READ_DELAY_FIVE,
                    ),
                ),
            selectedIndex = READ_DELAYS.indexOf(current.markAsReadDelaySeconds).coerceAtLeast(0),
            onSelect = { index ->
                onApply(
                    SettingsMutation.Reading(
                        current.copy(markAsReadDelaySeconds = READ_DELAYS[index]),
                    ),
                )
            },
        )
        PreferenceSwitch(
            label = stringResource(R.string.settings_disable_threading),
            checked = current.disableThreading,
            onCheckedChange = { enabled ->
                onApply(SettingsMutation.Reading(current.copy(disableThreading = enabled)))
            },
        )
    }
}

@Composable
private fun DeleteSettings(settings: AppSettings, onApply: (SettingsMutation) -> Unit) {
    val current = settings.reading
    PreferenceSection(stringResource(R.string.settings_section_delete)) {
        DeleteBehaviorChoice(settings, onApply)
        PreferenceSwitch(
            label = stringResource(R.string.settings_permanently_delete_junk),
            checked = current.permanentlyDeleteJunk,
            onCheckedChange = { enabled ->
                onApply(SettingsMutation.Reading(current.copy(permanentlyDeleteJunk = enabled)))
            },
        )
    }
}

@Composable
private fun DeleteBehaviorChoice(settings: AppSettings, onApply: (SettingsMutation) -> Unit) {
    val current = settings.reading
    val actions = DeleteAction.entries
    PreferenceChoice(
        title = stringResource(R.string.settings_delete_action),
        options =
            listOf(
                stringResource(R.string.settings_delete_trash),
                stringResource(R.string.settings_delete_trash_read),
                stringResource(R.string.settings_delete_permanent),
            ),
        selectedIndex = actions.indexOf(current.deleteAction),
        onSelect = { index ->
            onApply(SettingsMutation.Reading(current.copy(deleteAction = actions[index])))
        },
    )
}

@Composable
internal fun ComposingSettingsPane(
    settings: AppSettings,
    onBack: () -> Unit,
    onApply: (SettingsMutation) -> Unit,
    hasError: Boolean = false,
    onDismissError: () -> Unit = {},
) {
    PreferencePaneScaffold(
        titleResource = R.string.settings_composing,
        onBack = onBack,
        hasError = hasError,
        onDismissError = onDismissError,
    ) {
        ComposerSettings(settings, onApply)
        AttachmentReminderSettings(settings, onApply)
        SendingSettings(settings, onApply)
    }
}

@Composable
private fun ComposerSettings(settings: AppSettings, onApply: (SettingsMutation) -> Unit) {
    val current = settings.composing
    PreferenceSection(stringResource(R.string.settings_section_composer)) {
        PreferenceSwitch(
            label = stringResource(R.string.settings_auto_reply_identity),
            checked = current.autoSelectReplyIdentity,
            onCheckedChange = { enabled ->
                onApply(
                    SettingsMutation.Composing(current.copy(autoSelectReplyIdentity = enabled)),
                )
            },
        )
        PreferenceSwitch(
            label = stringResource(R.string.settings_plain_text_mode),
            checked = current.plainTextMode,
            onCheckedChange = { enabled ->
                onApply(SettingsMutation.Composing(current.copy(plainTextMode = enabled)))
            },
        )
    }
}

@Composable
private fun AttachmentReminderSettings(
    settings: AppSettings,
    onApply: (SettingsMutation) -> Unit,
) {
    val current = settings.composing
    PreferenceSection(stringResource(R.string.settings_section_attachment_reminder)) {
        PreferenceSwitch(
            label = stringResource(R.string.settings_attachment_reminder),
            checked = current.attachmentReminderEnabled,
            onCheckedChange = { enabled ->
                onApply(
                    SettingsMutation.Composing(current.copy(attachmentReminderEnabled = enabled)),
                )
            },
        )
        PreferenceTextField(
            label = stringResource(R.string.settings_attachment_keywords),
            value = current.attachmentReminderKeywords.joinToString(),
            onValueChange = { value ->
                onApply(
                    SettingsMutation.Composing(
                        current.copy(
                            attachmentReminderKeywords =
                                value
                                    .split(',')
                                    .map(String::trim)
                                    .filter(String::isNotBlank),
                        ),
                    ),
                )
            },
            supportingText = stringResource(R.string.settings_comma_separated),
        )
    }
}

@Composable
private fun SendingSettings(settings: AppSettings, onApply: (SettingsMutation) -> Unit) {
    val current = settings.composing
    PreferenceSection(stringResource(R.string.settings_section_sending)) {
        PreferenceChoice(
            title = stringResource(R.string.settings_send_delay),
            options =
                listOf(
                    stringResource(R.string.settings_send_immediately),
                    pluralStringResource(
                        R.plurals.settings_seconds,
                        SEND_DELAY_FIVE,
                        SEND_DELAY_FIVE,
                    ),
                    pluralStringResource(
                        R.plurals.settings_seconds,
                        SEND_DELAY_TEN,
                        SEND_DELAY_TEN,
                    ),
                    pluralStringResource(
                        R.plurals.settings_seconds,
                        SEND_DELAY_TWENTY,
                        SEND_DELAY_TWENTY,
                    ),
                    pluralStringResource(
                        R.plurals.settings_seconds,
                        SEND_DELAY_THIRTY,
                        SEND_DELAY_THIRTY,
                    ),
                ),
            selectedIndex = SEND_DELAYS.indexOf(current.sendDelaySeconds).coerceAtLeast(0),
            onSelect = { index ->
                onApply(
                    SettingsMutation.Composing(
                        current.copy(sendDelaySeconds = SEND_DELAYS[index]),
                    ),
                )
            },
        )
    }
}

private val READ_DELAYS = listOf(0, 1, READ_DELAY_THREE, READ_DELAY_FIVE)
private val SEND_DELAYS =
    listOf(0, SEND_DELAY_FIVE, SEND_DELAY_TEN, SEND_DELAY_TWENTY, SEND_DELAY_THIRTY)
private const val READ_DELAY_THREE = 3
private const val READ_DELAY_FIVE = 5
private const val SEND_DELAY_FIVE = 5
private const val SEND_DELAY_TEN = 10
private const val SEND_DELAY_TWENTY = 20
private const val SEND_DELAY_THIRTY = 30
