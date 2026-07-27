package dev.kosslan.mail.feature.calendar.month

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.feature.calendar.CalendarAction
import dev.kosslan.mail.feature.calendar.CalendarUiState
import dev.kosslan.mail.feature.calendar.DAYS_PER_WEEK
import dev.kosslan.mail.feature.calendar.MONTH_GRID_WEEKS
import dev.kosslan.mail.feature.calendar.monthTitleLabel
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters

/** Scrollable year overview; tapping a mini month returns to the month grid. */
@Composable
internal fun CalendarYearView(
    state: CalendarUiState,
    today: LocalDate,
    onAction: (CalendarAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState =
        rememberLazyListState(
            initialFirstVisibleItemIndex = yearIndexFor(state.selectedDate.year),
        )
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize().padding(horizontal = 12.dp),
    ) {
        items(count = CALENDAR_RANGE_YEARS, key = { it }) { index ->
            YearSection(
                year = CALENDAR_RANGE_START_YEAR + index,
                state = state,
                today = today,
                onAction = onAction,
            )
        }
    }
}

/** List index for [year], clamped into the shared 2000–2099 range. */
internal fun yearIndexFor(year: Int): Int =
    (year - CALENDAR_RANGE_START_YEAR).coerceIn(0, CALENDAR_RANGE_YEARS - 1)

@Composable
private fun YearSection(
    year: Int,
    state: CalendarUiState,
    today: LocalDate,
    onAction: (CalendarAction) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(
            text = year.toString(),
            modifier = Modifier.padding(vertical = 6.dp),
            color =
                if (year == today.year) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.headlineSmall,
        )
        repeat(MONTH_ROWS) { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(MONTHS_PER_ROW) { column ->
                    MiniMonth(
                        month = YearMonth.of(year, row * MONTHS_PER_ROW + column + 1),
                        state = state,
                        today = today,
                        onAction = onAction,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniMonth(
    month: YearMonth,
    state: CalendarUiState,
    today: LocalDate,
    onAction: (CalendarAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = LocalLocale.current.platformLocale
    val label = remember(month, locale) { month.month.getDisplayName(TextStyle.SHORT, locale) }
    val fullLabel = monthTitleLabel(month.atDay(1), locale)
    Column(
        modifier =
            modifier
                .semantics { contentDescription = fullLabel }
                .clickable {
                    // Preserve the day-of-month like the pager does on swipes.
                    onAction(
                        CalendarAction.DateActivated(
                            month.atDay(
                                state.selectedDate.dayOfMonth
                                    .coerceAtMost(month.lengthOfMonth()),
                            ),
                        ),
                    )
                }.padding(vertical = 6.dp),
    ) {
        Text(
            text = label,
            color =
                if (month == YearMonth.from(today)) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.labelLarge,
        )
        MiniMonthGrid(month, state, today)
    }
}

@Composable
private fun MiniMonthGrid(month: YearMonth, state: CalendarUiState, today: LocalDate) {
    val firstCell =
        month
            .atDay(1)
            .with(TemporalAdjusters.previousOrSame(state.display.firstDayOfWeek))
    repeat(MONTH_GRID_WEEKS) { week ->
        Row(modifier = Modifier.fillMaxWidth()) {
            repeat(DAYS_PER_WEEK) { day ->
                val date = firstCell.plusDays((week * DAYS_PER_WEEK + day).toLong())
                MiniMonthDay(
                    date = date,
                    inMonth = YearMonth.from(date) == month,
                    isToday = date == today,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun MiniMonthDay(
    date: LocalDate,
    inMonth: Boolean,
    isToday: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Surface(
            shape = CircleShape,
            color = if (isToday) MaterialTheme.colorScheme.primary else Color.Transparent,
            contentColor =
                if (isToday) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
        ) {
            Text(
                text = if (inMonth) date.dayOfMonth.toString() else "",
                modifier = Modifier.padding(1.dp),
                textAlign = TextAlign.Center,
                maxLines = 1,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

private const val MONTH_ROWS: Int = 4
private const val MONTHS_PER_ROW: Int = 3
