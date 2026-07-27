package dev.kosslan.mail.feature.mail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.ui.R as CoreUiR

@Composable
internal fun InboxBottomDock(
    searchQuery: String,
    selectedFilter: InboxFilter,
    onSearchChange: (String) -> Unit,
    onFilterSelect: (InboxFilter) -> Unit,
    action: @Composable () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = BOTTOM_DOCK_ALPHA)) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            InboxFilterMenu(selectedFilter, onFilterSelect)
            InboxSearchField(searchQuery, onSearchChange, Modifier.weight(1f))
            action()
        }
    }
}

@Composable
internal fun InboxComposeFab(onClick: () -> Unit, modifier: Modifier = Modifier) {
    FloatingActionButton(onClick = onClick, modifier = modifier) {
        Icon(
            painter = painterResource(R.drawable.ic_mail_compose),
            contentDescription = stringResource(R.string.mail_compose),
        )
    }
}

@Composable
private fun InboxSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val textColor = MaterialTheme.colorScheme.onSurface
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.height(DOCK_CONTROL_HEIGHT),
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = textColor),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        singleLine = true,
        decorationBox = { innerTextField ->
            Surface(
                shape = RoundedCornerShape(DOCK_CONTROL_RADIUS),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
            ) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(start = 12.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(CoreUiR.drawable.ic_app_search),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Box(
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (query.isEmpty()) {
                            Text(
                                text = stringResource(R.string.mail_search),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                        innerTextField()
                    }
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = { onQueryChange("") },
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                painter = painterResource(CoreUiR.drawable.ic_app_close),
                                contentDescription = stringResource(R.string.mail_clear_search),
                            )
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun InboxFilterMenu(selected: InboxFilter, onSelect: (InboxFilter) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        FilledTonalIconButton(
            onClick = { expanded = true },
            // Matches the search pill: same 48dp height and corner radius.
            modifier = Modifier.size(DOCK_CONTROL_HEIGHT),
            shape = RoundedCornerShape(DOCK_CONTROL_RADIUS),
            colors =
                IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                ),
        ) {
            Icon(
                painter = painterResource(CoreUiR.drawable.ic_app_filter_list),
                contentDescription = stringResource(R.string.mail_filter),
                tint =
                    if (selected == InboxFilter.ALL) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
            )
        }
        DockMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            InboxFilter.entries.forEach { filter ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(filter.labelResource()),
                            fontWeight =
                                if (selected == filter) FontWeight.Bold else FontWeight.Normal,
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelect(filter)
                    },
                )
            }
        }
    }
}

internal fun InboxFilter.labelResource(): Int = when (this) {
    InboxFilter.ALL -> R.string.mail_all
    InboxFilter.UNREAD -> R.string.mail_unread
    InboxFilter.STARRED -> R.string.mail_flagged
    InboxFilter.ATTACHMENTS -> R.string.mail_attachments
}

private const val BOTTOM_DOCK_ALPHA = 0.96f
private val DOCK_CONTROL_HEIGHT = 48.dp
private val DOCK_CONTROL_RADIUS = 24.dp
