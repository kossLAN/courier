package dev.kosslan.mail.feature.calendar.month

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.model.CalendarEvent
import dev.kosslan.mail.core.model.CalendarItemType
import dev.kosslan.mail.feature.calendar.CalendarAction
import dev.kosslan.mail.feature.calendar.CalendarUiState
import dev.kosslan.mail.feature.calendar.DAYS_PER_WEEK
import dev.kosslan.mail.feature.calendar.DEFAULT_EVENT_START
import dev.kosslan.mail.feature.calendar.MONTH_GRID_WEEKS
import dev.kosslan.mail.feature.calendar.R
import dev.kosslan.mail.feature.calendar.event.colorFor
import dev.kosslan.mail.feature.calendar.event.onEventColor
import dev.kosslan.mail.feature.calendar.eventStartTimeLabel
import dev.kosslan.mail.feature.calendar.eventsByDay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields

/** One month page: weekday header over six weeks of day cells. */
@Composable
internal fun CalendarMonthView(
    state: CalendarUiState,
    month: YearMonth,
    today: LocalDate,
    onAction: (CalendarAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val zone = remember { ZoneId.systemDefault() }
    val firstCell =
        month
            .atDay(1)
            .with(TemporalAdjusters.previousOrSame(state.display.firstDayOfWeek))
    val weeks =
        remember(firstCell) {
            List(MONTH_GRID_WEEKS) { week ->
                List(DAYS_PER_WEEK) { day ->
                    firstCell.plusDays((week * DAYS_PER_WEEK + day).toLong())
                }
            }
        }
    val eventIndex =
        remember(state.events, firstCell, zone) {
            eventsByDay(state.events, weeks.flatten(), zone)
        }
    Column(modifier = modifier.fillMaxSize().padding(horizontal = 4.dp)) {
        WeekdayHeader(
            firstDayOfWeek = state.display.firstDayOfWeek,
            showWeekNumbers = state.display.showWeekNumbers,
        )
        weeks.forEach { week ->
            MonthWeekRow(
                week = week,
                state = state,
                month = month,
                today = today,
                eventIndex = eventIndex,
                onAction = onAction,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun WeekdayHeader(firstDayOfWeek: DayOfWeek, showWeekNumbers: Boolean) {
    val locale = LocalLocale.current.platformLocale
    Row(modifier = Modifier.fillMaxWidth()) {
        if (showWeekNumbers) {
            Box(modifier = Modifier.width(WEEK_NUMBER_WIDTH))
        }
        List(DAYS_PER_WEEK) { firstDayOfWeek.plus(it.toLong()) }
            .forEach { day ->
                Text(
                    text = day.getDisplayName(TextStyle.SHORT, locale),
                    modifier = Modifier.weight(1f).padding(vertical = 10.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
    }
}

@Composable
private fun MonthWeekRow(
    week: List<LocalDate>,
    state: CalendarUiState,
    month: YearMonth,
    today: LocalDate,
    eventIndex: Map<LocalDate, List<CalendarEvent>>,
    onAction: (CalendarAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = LocalLocale.current.platformLocale
    Row(
        modifier = modifier.fillMaxWidth().padding(bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (state.display.showWeekNumbers) {
            Text(
                text = week.first().get(WeekFields.of(locale).weekOfWeekBasedYear()).toString(),
                modifier = Modifier.width(WEEK_NUMBER_WIDTH).padding(top = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelSmall,
            )
        }
        week.forEach { date ->
            MonthDayCell(
                state = state,
                date = date,
                month = month,
                today = today,
                events = eventIndex[date].orEmpty(),
                onAction = onAction,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun MonthDayCell(
    state: CalendarUiState,
    date: LocalDate,
    month: YearMonth,
    today: LocalDate,
    events: List<CalendarEvent>,
    onAction: (CalendarAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier =
            modifier.fillMaxHeight().combinedClickable(
                onClick = { onAction(CalendarAction.DateSelected(date)) },
                onLongClick = {
                    onAction(
                        CalendarAction.CreateRequested(
                            CalendarItemType.EVENT,
                            date.atTime(DEFAULT_EVENT_START),
                        ),
                    )
                },
            ),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 2.dp, vertical = 4.dp)
                    .alpha(if (YearMonth.from(date) == month) 1f else OUTSIDE_MONTH_ALPHA),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            DayNumber(
                day = date.dayOfMonth,
                isToday = date == today,
                isSelected = date == state.selectedDate,
            )
            MonthDayEvents(state, events, onAction)
        }
    }
}

@Composable
private fun MonthDayEvents(
    state: CalendarUiState,
    events: List<CalendarEvent>,
    onAction: (CalendarAction) -> Unit,
) {
    val locale = LocalLocale.current.platformLocale
    events.take(MAX_VISIBLE_DAY_EVENTS).forEach { event ->
        MonthEventChip(
            event = event,
            color = state.colorFor(event, MaterialTheme.colorScheme.primary),
            timeLabel =
                if (state.display.showTimeInMonth && !event.isAllDay) {
                    eventStartTimeLabel(event, state.display, locale)
                } else {
                    null
                },
            onClick = { onAction(CalendarAction.EventSelected(event)) },
        )
    }
    val overflow = events.size - MAX_VISIBLE_DAY_EVENTS
    if (overflow > 0) {
        Text(
            text = pluralStringResource(R.plurals.calendar_overflow_events, overflow, overflow),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
private fun DayNumber(day: Int, isToday: Boolean, isSelected: Boolean) {
    val (container, content) =
        when {
            isToday -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary

            isSelected ->
                MaterialTheme.colorScheme.secondaryContainer to
                    MaterialTheme.colorScheme.onSecondaryContainer

            else -> Color.Transparent to MaterialTheme.colorScheme.onSurface
        }
    Surface(
        modifier = Modifier.size(28.dp),
        shape = CircleShape,
        color = container,
        contentColor = content,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = day.toString(),
                fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.SemiBold,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun MonthEventChip(
    event: CalendarEvent,
    color: Color,
    timeLabel: String?,
    onClick: () -> Unit,
) {
    val contentColor = onEventColor(color)
    Surface(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = 2.dp)
                .clickable(onClick = onClick),
        color = color,
        contentColor = contentColor,
        shape = RoundedCornerShape(4.dp),
    ) {
        Text(
            text = if (timeLabel == null) event.title else "$timeLabel ${event.title}",
            modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

private const val MAX_VISIBLE_DAY_EVENTS: Int = 3
private const val OUTSIDE_MONTH_ALPHA: Float = 0.4f
private val WEEK_NUMBER_WIDTH = 24.dp
