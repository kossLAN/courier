package dev.kosslan.mail.feature.calendar

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.common.Clock
import dev.kosslan.mail.core.model.AppSettings
import dev.kosslan.mail.core.model.Calendar
import dev.kosslan.mail.core.model.CalendarEvent
import dev.kosslan.mail.core.model.CalendarEventKey
import dev.kosslan.mail.core.model.CalendarItemType
import dev.kosslan.mail.core.model.CalendarKey
import dev.kosslan.mail.core.model.CalendarSettings
import dev.kosslan.mail.core.model.TimeFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CalendarViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `calendars from every signed-in account start visible together`() = runTest(dispatcher) {
        val repository = FakeCalendarRepository()
        repository.calendars.value =
            listOf(
                Calendar(CalendarKey("personal-account", "acc-1", "default"), "Personal"),
                Calendar(CalendarKey("work-account", "acc-1", "default"), "Work"),
            )
        val viewModel =
            CalendarViewModel(
                FakeCalendarSessionManager(repository),
                FakeSettingsRepository(),
                Clock { NOW },
            )
        advanceUntilIdle()

        // Same JMAP account id on two different servers must stay distinct.
        assertEquals(
            setOf(
                CalendarKey("personal-account", "acc-1", "default"),
                CalendarKey("work-account", "acc-1", "default"),
            ),
            viewModel.state.value.visibleCalendars,
        )
    }

    @Test
    fun `an account connecting later appears without discarding hidden choices`() =
        runTest(dispatcher) {
            val repository = FakeCalendarRepository()
            val personal = CalendarKey("personal-account", "acc-1", "default")
            repository.calendars.value = listOf(Calendar(personal, "Personal"))
            val viewModel =
                CalendarViewModel(
                    FakeCalendarSessionManager(repository),
                    FakeSettingsRepository(),
                    Clock { NOW },
                )
            advanceUntilIdle()
            viewModel.onAction(CalendarAction.CalendarVisibilityChanged(personal, visible = false))
            advanceUntilIdle()

            val work = CalendarKey("work-account", "acc-1", "default")
            repository.calendars.value =
                listOf(Calendar(personal, "Personal"), Calendar(work, "Work"))
            advanceUntilIdle()

            assertEquals(setOf(work), viewModel.state.value.visibleCalendars)
        }

    @Test
    fun `observation covers the cached month and initializes visible calendars`() =
        runTest(dispatcher) {
            val repository = FakeCalendarRepository()
            val manager = FakeCalendarSessionManager(repository)
            val viewModel = CalendarViewModel(manager, FakeSettingsRepository(), Clock { NOW })
            repository.calendars.value =
                listOf(
                    Calendar(
                        key = CalendarKey("local-account", "acc-1", "personal"),
                        name = "Personal",
                        isVisible = true,
                    ),
                    Calendar(
                        key = CalendarKey("local-account", "acc-1", "hidden"),
                        name = "Hidden",
                        isVisible = false,
                    ),
                )

            advanceUntilIdle()

            assertEquals(LocalDate.of(2026, 7, 23), viewModel.state.value.selectedDate)
            assertEquals(
                setOf(CalendarKey("local-account", "acc-1", "personal")),
                viewModel.state.value.visibleCalendars,
            )
            // Observation carries one month of margin beyond the rendered
            // previous/current/next grids on each side.
            assertEquals(LocalDateTime.parse("2026-04-27T00:00:00"), repository.lastRange?.start)
            assertEquals(
                LocalDateTime.parse("2026-10-12T00:00:00"),
                repository.lastRange?.endExclusive,
            )
        }

    @Test
    fun `calendar selection remains account-qualified`() = runTest(dispatcher) {
        val repository = FakeCalendarRepository()
        repository.calendars.value =
            listOf(
                Calendar(CalendarKey("local-account", "acc-1", "default"), "Personal"),
                Calendar(CalendarKey("local-account", "acc-shared", "default"), "Team"),
            )
        val viewModel =
            CalendarViewModel(
                FakeCalendarSessionManager(repository),
                FakeSettingsRepository(),
                Clock { NOW },
            )
        advanceUntilIdle()

        viewModel.onAction(
            CalendarAction.CalendarVisibilityChanged(
                CalendarKey("local-account", "acc-1", "default"),
                visible = false,
            ),
        )
        advanceUntilIdle()

        assertFalse(
            CalendarKey("local-account", "acc-1", "default") in
                viewModel.state.value.visibleCalendars,
        )
        assertTrue(
            CalendarKey("local-account", "acc-shared", "default") in
                viewModel.state.value.visibleCalendars,
        )
    }

    @Test
    fun `date activation returns from the year overview to the month grid`() = runTest(dispatcher) {
        val repository = FakeCalendarRepository()
        repository.calendars.value =
            listOf(
                Calendar(
                    CalendarKey("local-account", "acc-1", "personal"),
                    "Personal",
                    isVisible = true,
                ),
            )
        val viewModel =
            CalendarViewModel(
                FakeCalendarSessionManager(repository),
                FakeSettingsRepository(),
                Clock { NOW },
            )
        viewModel.onAction(CalendarAction.ViewSelected(CalendarView.YEAR))
        advanceUntilIdle()

        viewModel.onAction(CalendarAction.DateActivated(LocalDate.of(2026, 9, 1)))
        advanceUntilIdle()

        assertEquals(CalendarView.MONTH, viewModel.state.value.view)
        assertEquals(LocalDate.of(2026, 9, 1), viewModel.state.value.selectedDate)
        assertEquals(LocalDateTime.parse("2026-06-29T00:00:00"), repository.lastRange?.start)
        assertEquals(
            LocalDateTime.parse("2026-12-07T00:00:00"),
            repository.lastRange?.endExclusive,
        )
    }

    @Test
    fun `view toggles never restart the event observation`() = runTest(dispatcher) {
        val repository = FakeCalendarRepository()
        repository.calendars.value =
            listOf(
                Calendar(
                    CalendarKey("local-account", "acc-1", "personal"),
                    "Personal",
                    isVisible = true,
                ),
            )
        val viewModel =
            CalendarViewModel(
                FakeCalendarSessionManager(repository),
                FakeSettingsRepository(),
                Clock { NOW },
            )
        advanceUntilIdle()
        val restarts = repository.observeEventsCalls

        viewModel.onAction(CalendarAction.ViewSelected(CalendarView.YEAR))
        viewModel.onAction(CalendarAction.ViewSelected(CalendarView.MONTH))
        advanceUntilIdle()

        assertEquals(restarts, repository.observeEventsCalls)
    }

    @Test
    fun `adjacent month swipes stay inside the observed window`() = runTest(dispatcher) {
        val repository = FakeCalendarRepository()
        repository.calendars.value =
            listOf(
                Calendar(
                    CalendarKey("local-account", "acc-1", "personal"),
                    "Personal",
                    isVisible = true,
                ),
            )
        val viewModel =
            CalendarViewModel(
                FakeCalendarSessionManager(repository),
                FakeSettingsRepository(),
                Clock { NOW },
            )
        advanceUntilIdle()
        val restarts = repository.observeEventsCalls

        viewModel.onAction(CalendarAction.DateSelected(LocalDate.of(2026, 7, 24)))
        advanceUntilIdle()

        assertEquals(restarts, repository.observeEventsCalls)

        // One month forward is covered by the margin; no restart.
        viewModel.onAction(CalendarAction.DateSelected(LocalDate.of(2026, 8, 5)))
        advanceUntilIdle()

        assertEquals(restarts, repository.observeEventsCalls)

        // A three-month jump leaves the window and re-centers it.
        viewModel.onAction(CalendarAction.DateSelected(LocalDate.of(2026, 10, 5)))
        advanceUntilIdle()

        assertEquals(restarts + 1, repository.observeEventsCalls)
    }

    @Test
    fun `search filters the exposed events without touching the observation`() =
        runTest(dispatcher) {
            val repository = FakeCalendarRepository()
            repository.calendars.value =
                listOf(
                    Calendar(
                        CalendarKey("local-account", "acc-1", "personal"),
                        "Personal",
                        isVisible = true,
                    ),
                )
            repository.events.value =
                listOf(
                    testEvent("meeting", CalendarItemType.EVENT),
                    testEvent("chore", CalendarItemType.TASK),
                )
            val viewModel =
                CalendarViewModel(
                    FakeCalendarSessionManager(repository),
                    FakeSettingsRepository(),
                    Clock { NOW },
                )
            advanceUntilIdle()
            val restarts = repository.observeEventsCalls

            viewModel.onAction(CalendarAction.SearchChanged("meet"))
            advanceUntilIdle()

            assertEquals(listOf("meeting"), viewModel.state.value.events.map { it.serverId })
            assertEquals(restarts, repository.observeEventsCalls)

            viewModel.onAction(CalendarAction.SearchChanged(""))
            advanceUntilIdle()

            assertEquals(2, viewModel.state.value.events.size)
        }

    @Test
    fun `tasks are hidden when the calendar setting disables them`() = runTest(dispatcher) {
        val repository = FakeCalendarRepository()
        repository.calendars.value =
            listOf(
                Calendar(
                    CalendarKey("local-account", "acc-1", "personal"),
                    "Personal",
                    isVisible = true,
                ),
            )
        repository.events.value =
            listOf(
                testEvent("meeting", CalendarItemType.EVENT),
                testEvent("chore", CalendarItemType.TASK),
            )
        val settings =
            FakeSettingsRepository(
                AppSettings(calendar = CalendarSettings(showTasksOnCalendar = false)),
            )
        val viewModel =
            CalendarViewModel(FakeCalendarSessionManager(repository), settings, Clock { NOW })
        advanceUntilIdle()

        assertEquals(listOf("meeting"), viewModel.state.value.events.map { it.serverId })
    }

    @Test
    fun `create at a slot prefills the editor start`() = runTest(dispatcher) {
        val repository = FakeCalendarRepository()
        repository.calendars.value =
            listOf(
                Calendar(
                    CalendarKey("local-account", "acc-1", "personal"),
                    "Personal",
                    mayWrite = true,
                ),
            )
        val viewModel =
            CalendarViewModel(
                FakeCalendarSessionManager(repository),
                FakeSettingsRepository(),
                Clock { NOW },
            )
        advanceUntilIdle()

        viewModel.onAction(
            CalendarAction.CreateRequested(
                CalendarItemType.EVENT,
                LocalDateTime.parse("2026-07-24T14:00:00"),
            ),
        )
        advanceUntilIdle()

        assertEquals("2026-07-24", viewModel.state.value.editor?.startDate)
        assertEquals("14:00", viewModel.state.value.editor?.startTime)
    }

    @Test
    fun `today flow starts from the injected clock`() = runTest(dispatcher) {
        val viewModel =
            CalendarViewModel(
                FakeCalendarSessionManager(FakeCalendarRepository()),
                FakeSettingsRepository(),
                Clock { NOW },
            )

        assertEquals(LocalDate.parse("2026-07-23"), viewModel.today.value)
    }

    @Test
    fun `saturday first day shifts the observed month window`() = runTest(dispatcher) {
        val repository = FakeCalendarRepository()
        repository.calendars.value =
            listOf(
                Calendar(
                    CalendarKey("local-account", "acc-1", "personal"),
                    "Personal",
                    isVisible = true,
                ),
            )
        val settings =
            FakeSettingsRepository(
                AppSettings(calendar = CalendarSettings(firstDayOfWeek = 6)),
            )
        val viewModel =
            CalendarViewModel(FakeCalendarSessionManager(repository), settings, Clock { NOW })
        advanceUntilIdle()

        assertEquals(DayOfWeek.SATURDAY, viewModel.state.value.display.firstDayOfWeek)
        assertEquals(LocalDateTime.parse("2026-04-25T00:00:00"), repository.lastRange?.start)
        assertEquals(
            LocalDateTime.parse("2026-10-10T00:00:00"),
            repository.lastRange?.endExclusive,
        )
    }

    @Test
    fun `time format changes do not restart the observation but week start does`() =
        runTest(dispatcher) {
            val repository = FakeCalendarRepository()
            repository.calendars.value =
                listOf(
                    Calendar(
                        CalendarKey("local-account", "acc-1", "personal"),
                        "Personal",
                        isVisible = true,
                    ),
                )
            val settings = FakeSettingsRepository()
            val viewModel =
                CalendarViewModel(FakeCalendarSessionManager(repository), settings, Clock { NOW })
            advanceUntilIdle()
            val restarts = repository.observeEventsCalls

            settings.settings.value =
                AppSettings(calendar = CalendarSettings(timeFormat = TimeFormat.TWELVE_HOUR))
            advanceUntilIdle()

            assertEquals(restarts, repository.observeEventsCalls)

            settings.settings.value =
                AppSettings(
                    calendar =
                        CalendarSettings(
                            timeFormat = TimeFormat.TWELVE_HOUR,
                            firstDayOfWeek = 7,
                        ),
                )
            advanceUntilIdle()

            assertEquals(restarts + 1, repository.observeEventsCalls)
        }

    @Test
    fun `time format threads into the display config`() = runTest(dispatcher) {
        val repository = FakeCalendarRepository()
        val settings =
            FakeSettingsRepository(
                AppSettings(calendar = CalendarSettings(timeFormat = TimeFormat.TWELVE_HOUR)),
            )
        val viewModel =
            CalendarViewModel(FakeCalendarSessionManager(repository), settings, Clock { NOW })
        advanceUntilIdle()

        assertEquals(TimeFormat.TWELVE_HOUR, viewModel.state.value.display.timeFormat)
    }

    @Test
    fun `refresh exposes typed network failure`() = runTest(dispatcher) {
        val repository =
            FakeCalendarRepository(
                refreshResult = AppResult.Failure(AppError.Network()),
            )
        val viewModel =
            CalendarViewModel(
                FakeCalendarSessionManager(repository),
                FakeSettingsRepository(),
                Clock { NOW },
            )
        viewModel.onAction(CalendarAction.Refresh)
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isRefreshing)
        assertEquals(CalendarError.NETWORK, viewModel.state.value.error)
    }

    private fun testEvent(id: String, type: CalendarItemType): CalendarEvent {
        val localStart = LocalDateTime.parse("2026-07-23T09:00:00")
        val start = localStart.atZone(ZONE).toInstant()
        return CalendarEvent(
            key = CalendarEventKey("local-account", "acc-1", id),
            serverId = id,
            uid = "uid-$id",
            calendarKeys = setOf(CalendarKey("local-account", "acc-1", "personal")),
            title = id,
            localStart = localStart,
            startInstant = start,
            endInstant = start.plusSeconds(3_600),
            type = type,
        )
    }

    private companion object {
        val ZONE: ZoneId = ZoneId.systemDefault()
        val NOW: Long =
            LocalDateTime
                .parse("2026-07-23T12:00:00")
                .atZone(ZONE)
                .toInstant()
                .toEpochMilli()
    }
}
