package dev.kosslan.mail.feature.calendar.month

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import dev.kosslan.mail.feature.calendar.CalendarAction
import dev.kosslan.mail.feature.calendar.CalendarUiState
import dev.kosslan.mail.feature.calendar.MONTHS_PER_YEAR
import java.time.LocalDate
import java.time.YearMonth

/**
 * Vertically paged months: swiping up toward earlier pages goes back in time,
 * swiping down goes forward.
 */
@Composable
internal fun CalendarMonthPager(
    state: CalendarUiState,
    today: LocalDate,
    onAction: (CalendarAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pagerState =
        rememberPagerState(
            initialPage = pageForMonth(YearMonth.from(state.selectedDate)),
            pageCount = { MONTH_PAGE_COUNT },
        )
    val currentOnAction by rememberUpdatedState(onAction)
    val currentSelected by rememberUpdatedState(state.selectedDate)
    LaunchedEffect(pagerState.settledPage) {
        val settled = monthForPage(pagerState.settledPage)
        val selected = YearMonth.from(currentSelected)
        // A selection outside the pager's range renders on a clamped page;
        // dispatching then would silently rewrite the user's date.
        if (selected != settled && selected in FIRST_PAGER_MONTH..LAST_PAGER_MONTH) {
            // Keep the day-of-month stable across month flips, like Apple.
            currentOnAction(
                CalendarAction.DateSelected(
                    settled.atDay(
                        currentSelected.dayOfMonth.coerceAtMost(settled.lengthOfMonth()),
                    ),
                ),
            )
        }
    }
    LaunchedEffect(state.selectedDate) {
        val target = pageForMonth(YearMonth.from(state.selectedDate))
        if (pagerState.currentPage != target && !pagerState.isScrollInProgress) {
            pagerState.scrollToPage(target)
        }
    }
    VerticalPager(state = pagerState, modifier = modifier.fillMaxSize()) { page ->
        CalendarMonthView(
            state = state,
            month = monthForPage(page),
            today = today,
            onAction = onAction,
        )
    }
}

/** Page for [month], clamped into the pager's range so out-of-range dates never overflow. */
internal fun pageForMonth(month: YearMonth): Int {
    val clamped = month.coerceIn(FIRST_PAGER_MONTH, LAST_PAGER_MONTH)
    return (clamped.year - CALENDAR_RANGE_START_YEAR) * MONTHS_PER_YEAR +
        clamped.monthValue - 1
}

internal fun monthForPage(page: Int): YearMonth = YearMonth.of(
    CALENDAR_RANGE_START_YEAR + page / MONTHS_PER_YEAR,
    page % MONTHS_PER_YEAR + 1,
)

/** Fixed anchor shared with the year overview; both surfaces cover 2000–2099. */
internal const val CALENDAR_RANGE_START_YEAR: Int = 2000
internal const val CALENDAR_RANGE_YEARS: Int = 100
internal const val MONTH_PAGE_COUNT: Int = CALENDAR_RANGE_YEARS * MONTHS_PER_YEAR
internal val FIRST_PAGER_MONTH: YearMonth = YearMonth.of(CALENDAR_RANGE_START_YEAR, 1)
internal val LAST_PAGER_MONTH: YearMonth =
    YearMonth.of(CALENDAR_RANGE_START_YEAR + CALENDAR_RANGE_YEARS - 1, MONTHS_PER_YEAR)
