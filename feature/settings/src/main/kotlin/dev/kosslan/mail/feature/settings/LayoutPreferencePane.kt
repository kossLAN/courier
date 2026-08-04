package dev.kosslan.mail.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.model.AppSettings
import dev.kosslan.mail.core.model.SwipeAction
import dev.kosslan.mail.core.model.SwipeSettings
import dev.kosslan.mail.core.ui.R as CoreUiR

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
        SwipeDirectionSection(
            title = stringResource(R.string.settings_swipe_left),
            description = stringResource(R.string.settings_swipe_left_description),
            actions = settings.swipe.leftActions,
            onChange = { updated ->
                onApply(SettingsMutation.Swipe(settings.swipe.copy(leftActions = updated)))
            },
        )
        SwipeDirectionSection(
            title = stringResource(R.string.settings_swipe_right),
            description = stringResource(R.string.settings_swipe_right_description),
            actions = settings.swipe.rightActions,
            onChange = { updated ->
                onApply(SettingsMutation.Swipe(settings.swipe.copy(rightActions = updated)))
            },
        )
    }
}

/** One swipe direction's ordered actions with add, remove, and reorder. */
@Composable
private fun SwipeDirectionSection(
    title: String,
    description: String,
    actions: List<SwipeAction>,
    onChange: (List<SwipeAction>) -> Unit,
) {
    PreferenceSection(title) {
        Text(
            text = description,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        if (actions.isEmpty()) {
            Text(
                text = stringResource(R.string.settings_swipe_none),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        actions.forEachIndexed { index, action ->
            SwipeActionRow(
                action = action,
                isPrimary = index == 0,
                onMoveUp =
                    if (index > 0) {
                        { onChange(actions.swapped(index, index - 1)) }
                    } else {
                        null
                    },
                onMoveDown =
                    if (index < actions.lastIndex) {
                        { onChange(actions.swapped(index, index + 1)) }
                    } else {
                        null
                    },
                onRemove = { onChange(actions - action) },
            )
        }
        val remaining = SwipeAction.entries - actions.toSet()
        if (actions.size < SwipeSettings.MAX_SWIPE_ACTIONS && remaining.isNotEmpty()) {
            AddSwipeActionRow(
                remaining = remaining,
                onAdd = { added -> onChange(actions + added) },
            )
        }
    }
}

@Composable
private fun SwipeActionRow(
    action: SwipeAction,
    isPrimary: Boolean,
    onMoveUp: (() -> Unit)?,
    onMoveDown: (() -> Unit)?,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(action.label()),
                style = MaterialTheme.typography.bodyLarge,
            )
            if (isPrimary) {
                Text(
                    text = stringResource(R.string.settings_swipe_primary_hint),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        ReorderButton(
            description = stringResource(R.string.settings_swipe_move_up),
            rotation = UPWARD_ROTATION,
            onClick = onMoveUp,
        )
        ReorderButton(
            description = stringResource(R.string.settings_swipe_move_down),
            rotation = 0f,
            onClick = onMoveDown,
        )
        IconButton(onClick = onRemove) {
            Icon(
                painter = painterResource(CoreUiR.drawable.ic_app_close),
                contentDescription = stringResource(R.string.settings_swipe_remove),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun ReorderButton(description: String, rotation: Float, onClick: (() -> Unit)?) {
    IconButton(onClick = onClick ?: {}, enabled = onClick != null) {
        Icon(
            painter = painterResource(CoreUiR.drawable.ic_app_arrow_drop_down),
            contentDescription = description,
            modifier = Modifier.rotate(rotation),
        )
    }
}

@Composable
private fun AddSwipeActionRow(remaining: List<SwipeAction>, onAdd: (SwipeAction) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable { expanded = true }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(CoreUiR.drawable.ic_app_add),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = stringResource(R.string.settings_swipe_add),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            remaining.forEach { action ->
                DropdownMenuItem(
                    text = { Text(stringResource(action.label())) },
                    onClick = {
                        expanded = false
                        onAdd(action)
                    },
                )
            }
        }
    }
}

private fun SwipeAction.label(): Int = when (this) {
    SwipeAction.DELETE -> R.string.settings_action_delete
    SwipeAction.SPAM -> R.string.settings_action_spam
    SwipeAction.READ -> R.string.settings_action_read
    SwipeAction.STAR -> R.string.settings_action_star
}

private fun List<SwipeAction>.swapped(first: Int, second: Int): List<SwipeAction> =
    toMutableList().apply {
        val held = this[first]
        this[first] = this[second]
        this[second] = held
    }

/** Flips the drop-down arrow into the move-up control. */
private const val UPWARD_ROTATION = 180f
