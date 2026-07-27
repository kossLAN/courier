package dev.kosslan.mail.feature.calendar.calendars

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.model.Calendar
import dev.kosslan.mail.core.ui.R as CoreUiR
import dev.kosslan.mail.core.ui.materialGroupShape
import dev.kosslan.mail.feature.calendar.CalendarAction
import dev.kosslan.mail.feature.calendar.CalendarUiState
import dev.kosslan.mail.feature.calendar.R
import dev.kosslan.mail.feature.calendar.event.displayColor

/** Apple-style calendars sheet: visibility toggles grouped by source. */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun CalendarListSheet(
    state: CalendarUiState,
    onAction: (CalendarAction) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        CalendarListSheetContent(state, onAction)
    }
}

@Composable
internal fun CalendarListSheetContent(state: CalendarUiState, onAction: (CalendarAction) -> Unit) {
    val sections = calendarSections(state.calendars)
    LazyColumn(modifier = Modifier.fillMaxWidth()) {
        item(key = "title") {
            Text(
                text = stringResource(R.string.calendar_calendars),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                style = MaterialTheme.typography.titleLarge,
            )
        }
        sections.forEach { (headingResource, calendars) ->
            item(key = "heading-$headingResource") {
                CalendarSectionHeading(headingResource)
            }
            items(calendars.size, key = { calendars[it].key.toString() }) { index ->
                val calendar = calendars[index]
                CalendarVisibilityRow(
                    calendar = calendar,
                    checked = calendar.key in state.visibleCalendars,
                    onCheckedChange = {
                        onAction(CalendarAction.CalendarVisibilityChanged(calendar.key, it))
                    },
                    modifier =
                        Modifier.padding(
                            start = 12.dp,
                            end = 12.dp,
                            bottom = if (index == calendars.size - 1) 0.dp else 2.dp,
                        ),
                    shape = materialGroupShape(index, calendars.size),
                )
            }
        }
    }
}

private fun calendarSections(calendars: List<Calendar>): List<Pair<Int, List<Calendar>>> = listOf(
    R.string.calendar_my_calendars to calendars.filter { !it.isShared && !it.isBirthday },
    R.string.calendar_shared_section to calendars.filter { it.isShared },
    R.string.calendar_other_section to calendars.filter { it.isBirthday },
).filter { it.second.isNotEmpty() }

@Composable
private fun CalendarVisibilityRow(
    calendar: Calendar,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    shape: Shape,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = { onCheckedChange(!checked) },
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        ListItem(
            headlineContent = {
                Text(
                    if (calendar.isBirthday) {
                        stringResource(R.string.calendar_birthdays)
                    } else {
                        calendar.name
                    },
                )
            },
            supportingContent =
                if (calendar.isShared) {
                    { Text(stringResource(R.string.calendar_shared)) }
                } else {
                    null
                },
            leadingContent = {
                Box(
                    modifier =
                        Modifier
                            .size(18.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(
                                calendar.displayColor(MaterialTheme.colorScheme.primary),
                            ),
                )
            },
            trailingContent = {
                Checkbox(checked = checked, onCheckedChange = null)
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
    }
}

@Composable
private fun CalendarSectionHeading(labelResource: Int) {
    Text(
        text = stringResource(labelResource),
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp),
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.labelLarge,
    )
}
