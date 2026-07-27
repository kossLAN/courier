package dev.kosslan.mail.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.kosslan.mail.core.model.AppSettings
import dev.kosslan.mail.core.model.SwipeAction
import dev.kosslan.mail.core.model.SwipeMode

@Composable
internal fun LayoutSettingsPane(
    settings: AppSettings,
    onBack: () -> Unit,
    onApply: (SettingsMutation) -> Unit,
    hasError: Boolean = false,
    onDismissError: () -> Unit = {},
) {
    PreferencePaneScaffold(
        titleResource = R.string.settings_layout,
        onBack = onBack,
        hasError = hasError,
        onDismissError = onDismissError,
    ) {
        PreferenceSection(stringResource(R.string.settings_section_message_list)) {
            PreferenceSwitch(
                label = stringResource(R.string.settings_show_preview),
                checked = settings.reading.showPreview,
                onCheckedChange = { enabled ->
                    onApply(SettingsMutation.Reading(settings.reading.copy(showPreview = enabled)))
                },
            )
        }
        SwipeSettingsSection(settings, onApply)
    }
}

@Composable
private fun SwipeSettingsSection(settings: AppSettings, onApply: (SettingsMutation) -> Unit) {
    PreferenceSection(stringResource(R.string.settings_section_swipe_actions)) {
        SwipeActionChoice(
            title = stringResource(R.string.settings_swipe_left),
            selected = settings.swipe.leftAction,
            onSelect = { selected ->
                onApply(SettingsMutation.Swipe(settings.swipe.copy(leftAction = selected)))
            },
        )
        SwipeActionChoice(
            title = stringResource(R.string.settings_swipe_right),
            selected = settings.swipe.rightAction,
            onSelect = { selected ->
                onApply(SettingsMutation.Swipe(settings.swipe.copy(rightAction = selected)))
            },
        )
        val modes = SwipeMode.entries
        PreferenceChoice(
            title = stringResource(R.string.settings_swipe_mode),
            options =
                listOf(
                    stringResource(R.string.settings_swipe_instant),
                    stringResource(R.string.settings_swipe_reveal),
                ),
            selectedIndex = modes.indexOf(settings.swipe.mode),
            onSelect = { index ->
                onApply(SettingsMutation.Swipe(settings.swipe.copy(mode = modes[index])))
            },
        )
    }
}

@Composable
private fun SwipeActionChoice(
    title: String,
    selected: SwipeAction,
    onSelect: (SwipeAction) -> Unit,
) {
    val actions = SwipeAction.entries
    PreferenceChoice(
        title = title,
        options = swipeActionLabels(),
        selectedIndex = actions.indexOf(selected),
        onSelect = { index -> onSelect(actions[index]) },
    )
}

@Composable
private fun swipeActionLabels(): List<String> = listOf(
    stringResource(R.string.settings_action_none),
    stringResource(R.string.settings_action_archive),
    stringResource(R.string.settings_action_delete),
    stringResource(R.string.settings_action_spam),
    stringResource(R.string.settings_action_read),
    stringResource(R.string.settings_action_star),
    stringResource(R.string.settings_action_pin),
    stringResource(R.string.settings_action_move),
)
