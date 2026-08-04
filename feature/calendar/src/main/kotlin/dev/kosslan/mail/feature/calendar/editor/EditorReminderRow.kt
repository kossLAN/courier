package dev.kosslan.mail.feature.calendar.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.ui.materialGroupShape
import dev.kosslan.mail.feature.calendar.R

/** The reminder as a picker row: preset offsets beat typing minute counts. */
@Composable
internal fun EditorReminderRow(value: String, onChange: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Surface(
            modifier = Modifier.fillMaxWidth().clickable { expanded = true },
            shape = materialGroupShape(index = 0, itemCount = 1),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.calendar_reminder_label),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    text = reminderLabel(value),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            reminderChoices(value).forEach { choice ->
                DropdownMenuItem(
                    text = { Text(reminderLabel(choice)) },
                    onClick = {
                        expanded = false
                        onChange(choice)
                    },
                )
            }
        }
    }
}

/** The preset offsets, keeping a nonstandard stored value selectable. */
private fun reminderChoices(current: String): List<String> {
    val presets = listOf("", "0", "5", "10", "15", "30", "60", "1440")
    val custom = current.toIntOrNull()?.toString()
    return if (custom != null && custom !in presets) presets + custom else presets
}

@Composable
private fun reminderLabel(value: String): String {
    val minutes = value.toIntOrNull() ?: return stringResource(R.string.calendar_reminder_none)
    return when (minutes) {
        0 -> stringResource(R.string.calendar_reminder_at_start)

        MINUTES_PER_HOUR -> stringResource(R.string.calendar_reminder_hour_before)

        MINUTES_PER_DAY_CHOICE -> stringResource(R.string.calendar_reminder_day_before)

        else ->
            pluralStringResource(R.plurals.calendar_reminder_minutes_before, minutes, minutes)
    }
}

private const val MINUTES_PER_HOUR = 60
private const val MINUTES_PER_DAY_CHOICE = 1_440
