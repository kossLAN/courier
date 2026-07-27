package dev.kosslan.mail.feature.calendar.month

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.model.CalendarEvent
import dev.kosslan.mail.feature.calendar.CalendarAction
import dev.kosslan.mail.feature.calendar.CalendarUiState
import dev.kosslan.mail.feature.calendar.R
import dev.kosslan.mail.feature.calendar.coversDay
import dev.kosslan.mail.feature.calendar.event.colorFor
import dev.kosslan.mail.feature.calendar.event.onEventColor
import dev.kosslan.mail.feature.calendar.eventStartTimeLabel
import dev.kosslan.mail.feature.calendar.fullDateLabel
import java.time.ZoneId

/** Apple-style pane under the month grid listing the selected day's events. */
@Composable
internal fun MonthDayList(
    state: CalendarUiState,
    onAction: (CalendarAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val zone = remember { ZoneId.systemDefault() }
    val locale = LocalLocale.current.platformLocale
    val events =
        remember(state.events, state.selectedDate, zone) {
            state.events
                .filter { it.coversDay(state.selectedDate, zone) }
                .sortedBy(CalendarEvent::startInstant)
        }
    Column(modifier = modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Text(
            text = fullDateLabel(state.selectedDate, locale),
            modifier = Modifier.padding(vertical = 6.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.labelLarge,
        )
        if (events.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.calendar_day_empty),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(events, key = { it.key.toString() }) { event ->
                    DayEventCard(
                        event = event,
                        color = state.colorFor(event, MaterialTheme.colorScheme.primary),
                        timeLabel =
                            if (event.isAllDay) {
                                stringResource(R.string.calendar_all_day)
                            } else {
                                eventStartTimeLabel(event, state.display, locale)
                            },
                        onClick = { onAction(CalendarAction.EventSelected(event)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DayEventCard(
    event: CalendarEvent,
    color: Color,
    timeLabel: String,
    onClick: () -> Unit,
) {
    val contentColor = onEventColor(color)
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = color,
        contentColor = contentColor,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = event.title,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = timeLabel,
                maxLines = 1,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
