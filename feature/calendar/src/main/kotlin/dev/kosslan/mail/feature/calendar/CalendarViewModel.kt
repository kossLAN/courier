package dev.kosslan.mail.feature.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.common.Clock
import dev.kosslan.mail.core.data.calendar.CalendarRepository
import dev.kosslan.mail.core.data.session.AccountSessionManager
import dev.kosslan.mail.core.data.settings.SettingsRepository
import dev.kosslan.mail.core.model.CalendarEvent
import dev.kosslan.mail.core.model.CalendarItemType
import dev.kosslan.mail.core.model.CalendarRange
import dev.kosslan.mail.core.model.CalendarSettings
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Retains calendar view state and observes every connected account's expanded
 * event cache as one calendar. Each event carries the calendar it was made on,
 * and the repository routes writes back to that account.
 */
@HiltViewModel
@Suppress("TooManyFunctions") // Owns calendar observation and navigation for one screen.
public class CalendarViewModel @Inject internal constructor(
    accountSessionManager: AccountSessionManager,
    private val settingsRepository: SettingsRepository,
    private val clock: Clock,
) : ViewModel() {
    private val deviceZone: ZoneId = ZoneId.systemDefault()
    private val mutableState = MutableStateFlow(CalendarUiState(selectedDate = today()))
    private val effectChannel = Channel<CalendarEffect>(Channel.BUFFERED)
    private val repository: CalendarRepository? =
        accountSessionManager.unifiedCalendarRepository()
    private var eventJob: Job? = null
    private var visibilityInitialized = false
    private val mutations =
        CalendarMutationCoordinator(
            state = mutableState,
            effects = effectChannel,
            repository = { repository },
            scope = viewModelScope,
        )

    internal val state: StateFlow<CalendarUiState> = mutableState.asStateFlow()
    internal val effects: Flow<CalendarEffect> = effectChannel.receiveAsFlow()

    /**
     * Wall-clock date driving today styling; every consumer is day-granular,
     * so it ticks once at local midnight instead of every minute. Cold until
     * collected so virtual-time tests never spin on the ticker.
     */
    internal val today: StateFlow<LocalDate> =
        flow {
            while (true) {
                emit(today())
                delay(millisUntilNextLocalMidnight())
            }
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(TODAY_TICKER_STOP_MS),
            today(),
        )

    // Raw events from the active observation, before the search filter.
    private var observedEvents: List<CalendarEvent> = emptyList()
    private var observedRange: CalendarRange? = null

    init {
        if (repository == null) {
            mutableState.update { it.copy(error = CalendarError.UNSUPPORTED) }
        } else {
            observeCalendars()
            observeSettings()
            // Populate the cache as soon as the screen opens instead of
            // waiting for the next account-wide sync pass.
            refresh()
        }
    }

    internal fun onAction(action: CalendarAction) {
        if (mutations.handle(action) || handleNavigation(action)) return
        when (action) {
            is CalendarAction.SearchChanged ->
                mutableState.update {
                    it.copy(
                        searchQuery = action.query,
                        events = observedEvents.matching(action.query),
                    )
                }

            is CalendarAction.CalendarVisibilityChanged -> setCalendarVisibility(action)

            is CalendarAction.EventSelected ->
                effectChannel.trySend(CalendarEffect.OpenEvent(action.event))

            CalendarAction.Refresh -> refresh()

            CalendarAction.DismissError -> mutableState.update { it.copy(error = null) }

            else -> Unit
        }
    }

    private fun handleNavigation(action: CalendarAction): Boolean {
        when (action) {
            is CalendarAction.ViewSelected -> selectView(action.view)
            is CalendarAction.DateSelected -> selectDate(action.date)
            is CalendarAction.DateActivated -> activateDate(action.date)
            CalendarAction.Today -> selectDate(today())
            else -> return false
        }
        return true
    }

    /**
     * The calendar spans every account, so its rendering preferences are read
     * from the global document rather than resolved against one account's
     * replacements.
     */
    private fun observeSettings() {
        viewModelScope.launch {
            settingsRepository.observeGlobal().collect { settings ->
                applyCalendarSettings(settings.calendar)
            }
        }
    }

    private fun applyCalendarSettings(settings: CalendarSettings) {
        val before = mutableState.value.display
        mutableState.update { state ->
            state.copy(
                display =
                    CalendarDisplayConfig(
                        firstDayOfWeek =
                            DayOfWeek.of(
                                settings.firstDayOfWeek.coerceIn(
                                    DayOfWeek.MONDAY.value,
                                    DayOfWeek.SUNDAY.value,
                                ),
                            ),
                        timeFormat = settings.timeFormat,
                        showWeekNumbers = settings.showWeekNumbers,
                        showTimeInMonth = settings.showTimeInMonth,
                        showTasks = settings.showTasksOnCalendar,
                    ),
            )
        }
        val after = mutableState.value.display
        if (before.firstDayOfWeek != after.firstDayOfWeek || before.showTasks != after.showTasks) {
            observeEvents()
        }
    }

    private fun observeCalendars() {
        val currentRepository = repository ?: return
        viewModelScope.launch {
            currentRepository.observeCalendars().collect { calendars ->
                val visible =
                    if (visibilityInitialized) {
                        // An account connecting later brings calendars the
                        // reader has never had a chance to hide, so show them
                        // and keep the choices already made about the rest.
                        val known = mutableState.value.calendars.mapTo(mutableSetOf()) { it.key }
                        val retained = mutableState.value.visibleCalendars
                        calendars
                            .filter { calendar ->
                                if (calendar.key in known) {
                                    calendar.key in retained
                                } else {
                                    calendar.isVisible
                                }
                            }.mapTo(mutableSetOf()) { it.key }
                    } else {
                        visibilityInitialized = true
                        calendars.filter { it.isVisible }.mapTo(mutableSetOf()) { it.key }
                    }
                mutableState.update {
                    it.copy(calendars = calendars, visibleCalendars = visible)
                }
                observeEvents()
            }
        }
    }

    private fun observeEvents() {
        eventJob?.cancel()
        observedRange = null
        observedEvents = emptyList()
        val currentRepository = repository ?: return
        val currentState = mutableState.value
        if (visibilityInitialized && currentState.visibleCalendars.isEmpty()) {
            mutableState.update { it.copy(events = emptyList()) }
            return
        }
        val range = currentState.observationRange()
        observedRange = range
        eventJob =
            viewModelScope.launch {
                currentRepository
                    .observeEvents(
                        range = range,
                        visibleCalendars = currentState.visibleCalendars,
                    ).collect { events ->
                        mutableState.update { state ->
                            observedEvents =
                                if (state.display.showTasks) {
                                    events
                                } else {
                                    events.filter { it.type != CalendarItemType.TASK }
                                }
                            state.copy(events = observedEvents.matching(state.searchQuery))
                        }
                    }
            }
    }

    // The month and year views render from the same observation, so a pure
    // view toggle must not restart it.
    private fun selectView(view: CalendarView) {
        mutableState.update { it.copy(view = view) }
    }

    private fun selectDate(date: LocalDate) {
        mutableState.update { it.copy(selectedDate = date) }
        val needed = mutableState.value.range()
        val observed = observedRange
        val covered =
            observed != null &&
                needed.start >= observed.start &&
                needed.endExclusive <= observed.endExclusive
        // The observation window is one month wider than the grid needs on
        // each side, so adjacent-month swipes stay inside it; a restart
        // re-expands the whole cached table, so skip it while covered.
        if (!covered) observeEvents()
    }

    private fun activateDate(date: LocalDate) {
        mutableState.update { it.copy(view = CalendarView.MONTH) }
        selectDate(date)
    }

    private fun setCalendarVisibility(action: CalendarAction.CalendarVisibilityChanged) {
        mutableState.update { state ->
            val visible =
                state.visibleCalendars.toMutableSet().apply {
                    if (action.visible) add(action.key) else remove(action.key)
                }
            state.copy(visibleCalendars = visible)
        }
        observeEvents()
    }

    private fun refresh() {
        val currentRepository = repository
        if (currentRepository == null) {
            mutableState.update { it.copy(error = CalendarError.UNSUPPORTED) }
            return
        }
        viewModelScope.launch {
            mutableState.update { it.copy(isRefreshing = true, error = null) }
            val result = currentRepository.refresh()
            mutableState.update {
                it.copy(
                    isRefreshing = false,
                    error = (result as? AppResult.Failure)?.error?.toCalendarError(),
                )
            }
        }
    }

    private fun today(): LocalDate = nowLocal().toLocalDate()

    private fun millisUntilNextLocalMidnight(): Long {
        val nextMidnight =
            today()
                .plusDays(1)
                .atStartOfDay(deviceZone)
                .toInstant()
                .toEpochMilli()
        return (nextMidnight - clock.nowEpochMillis()).coerceAtLeast(MIN_TICK_MILLIS)
    }

    private fun nowLocal(): LocalDateTime =
        Instant.ofEpochMilli(clock.nowEpochMillis()).atZone(deviceZone).toLocalDateTime()
}

/** Days the month pager actually renders: previous, current, and next grid. */
private fun CalendarUiState.range(): CalendarRange = CalendarRange(
    start = gridStart(selectedDate.withDayOfMonth(1).minusMonths(1)),
    endExclusive =
        gridStart(selectedDate.withDayOfMonth(1).plusMonths(1))
            .plusWeeks(MONTH_GRID_WEEKS.toLong()),
)

/**
 * [range] plus one month of margin per side, so an adjacent-month swipe's
 * needed range is still covered and only larger jumps restart the observation.
 */
private fun CalendarUiState.observationRange(): CalendarRange = CalendarRange(
    start = gridStart(selectedDate.withDayOfMonth(1).minusMonths(2)),
    endExclusive =
        gridStart(selectedDate.withDayOfMonth(1).plusMonths(2))
            .plusWeeks(MONTH_GRID_WEEKS.toLong()),
)

private fun CalendarUiState.gridStart(firstOfMonth: LocalDate): LocalDateTime = LocalDateTime.of(
    firstOfMonth.with(TemporalAdjusters.previousOrSame(display.firstDayOfWeek)),
    LocalTime.MIDNIGHT,
)

private fun List<CalendarEvent>.matching(query: String): List<CalendarEvent> {
    val needle = query.trim()
    if (needle.isEmpty()) return this
    return filter { event ->
        event.title.contains(needle, ignoreCase = true) ||
            event.description?.contains(needle, ignoreCase = true) == true
    }
}

internal fun AppError.toCalendarError(): CalendarError = when (this) {
    is AppError.Authentication -> CalendarError.AUTHENTICATION
    is AppError.Network, AppError.Offline, is AppError.RateLimited -> CalendarError.NETWORK
    is AppError.Storage -> CalendarError.STORAGE
    is AppError.Conflict, is AppError.Method, is AppError.Protocol -> CalendarError.SERVER
}

private const val MIN_TICK_MILLIS: Long = 1_000
private const val TODAY_TICKER_STOP_MS: Long = 5_000
