package dev.kosslan.mail.feature.calendar

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.model.Calendar
import dev.kosslan.mail.core.model.CalendarItemType
import dev.kosslan.mail.core.ui.R as CoreUiR
import dev.kosslan.mail.feature.calendar.calendars.CalendarListSheet
import dev.kosslan.mail.feature.calendar.month.CalendarMonthPager
import dev.kosslan.mail.feature.calendar.month.CalendarYearView
import dev.kosslan.mail.feature.calendar.month.MonthDayList
import java.time.LocalDate

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun CalendarScreen(
    state: CalendarUiState,
    today: LocalDate,
    onAction: (CalendarAction) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var calendarsVisible by rememberSaveable { mutableStateOf(false) }
    val canWrite = state.calendars.any(Calendar::mayWrite) && !state.isMutating
    val drillTarget = drillUpTarget(state.view)
    BackHandler {
        if (drillTarget != null) {
            onAction(CalendarAction.ViewSelected(drillTarget))
        } else {
            onBack()
        }
    }
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            CalendarTopBar(
                state = state,
                canWrite = canWrite,
                onBack = onBack,
                onAction = onAction,
            )
        },
        bottomBar = {
            CalendarBottomDock(
                state = state,
                todayDayOfMonth = today.dayOfMonth,
                onOpenCalendars = { calendarsVisible = true },
                onAction = onAction,
            )
        },
        floatingActionButton = { if (canWrite) NewEventFab(onAction) },
    ) { innerPadding ->
        CalendarContent(
            state = state,
            today = today,
            onAction = onAction,
            modifier = Modifier.fillMaxSize().padding(innerPadding),
        )
    }
    if (calendarsVisible) {
        CalendarListSheet(
            state = state,
            onAction = onAction,
            onDismiss = { calendarsVisible = false },
        )
    }
}

@Composable
private fun NewEventFab(onAction: (CalendarAction) -> Unit) {
    FloatingActionButton(
        onClick = { onAction(CalendarAction.CreateRequested(CalendarItemType.EVENT)) },
    ) {
        Icon(
            painter = painterResource(CoreUiR.drawable.ic_app_add),
            contentDescription = stringResource(R.string.calendar_new_event),
        )
    }
}

@Composable
private fun CalendarContent(
    state: CalendarUiState,
    today: LocalDate,
    onAction: (CalendarAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        AnimatedContent(
            targetState = state.view,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "calendar-view",
        ) { view ->
            CalendarBody(
                state = state,
                view = view,
                today = today,
                onAction = onAction,
            )
        }
        if (state.isRefreshing) {
            LinearProgressIndicator(
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
            )
        }
        state.error?.let { error ->
            CalendarErrorSnackbar(
                error = error,
                onDismiss = { onAction(CalendarAction.DismissError) },
                modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
            )
        }
    }
}

@Composable
private fun CalendarBody(
    state: CalendarUiState,
    view: CalendarView,
    today: LocalDate,
    onAction: (CalendarAction) -> Unit,
) {
    when (view) {
        CalendarView.MONTH ->
            Column {
                CalendarMonthPager(
                    state = state,
                    today = today,
                    onAction = onAction,
                    modifier = Modifier.weight(MONTH_PAGER_WEIGHT),
                )
                MonthDayList(
                    state = state,
                    onAction = onAction,
                    modifier = Modifier.weight(DAY_LIST_WEIGHT),
                )
            }

        CalendarView.YEAR ->
            CalendarYearView(
                state = state,
                today = today,
                onAction = onAction,
            )
    }
}

@Composable
private fun CalendarErrorSnackbar(
    error: CalendarError,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Snackbar(
        modifier = modifier,
        action = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.calendar_dismiss))
            }
        },
        containerColor = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
    ) {
        Text(stringResource(error.messageResource()))
    }
}

private fun CalendarError.messageResource(): Int = when (this) {
    CalendarError.AUTHENTICATION -> R.string.calendar_error_authentication
    CalendarError.NETWORK -> R.string.calendar_error_network
    CalendarError.SERVER -> R.string.calendar_error_server
    CalendarError.STORAGE -> R.string.calendar_error_storage
    CalendarError.UNSUPPORTED -> R.string.calendar_error_unsupported
}

private const val MONTH_PAGER_WEIGHT: Float = 1.5f
private const val DAY_LIST_WEIGHT: Float = 1f
