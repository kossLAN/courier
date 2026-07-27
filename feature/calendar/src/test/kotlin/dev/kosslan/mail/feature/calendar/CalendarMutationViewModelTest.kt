package dev.kosslan.mail.feature.calendar

import dev.kosslan.mail.core.common.Clock
import dev.kosslan.mail.core.model.Calendar
import dev.kosslan.mail.core.model.CalendarItemType
import dev.kosslan.mail.core.model.CalendarKey
import dev.kosslan.mail.core.model.CalendarParticipant
import dev.kosslan.mail.core.model.CalendarParticipationStatus
import dev.kosslan.mail.core.model.CalendarRecurrenceFrequency
import dev.kosslan.mail.core.model.CalendarRecurrenceRule
import dev.kosslan.mail.core.model.RecurrenceEditScope
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CalendarMutationViewModelTest {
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
    fun `new task validates and creates through the repository`() = runTest(dispatcher) {
        val repository = FakeCalendarRepository()
        val viewModel = connectedViewModel(repository)

        viewModel.onAction(CalendarAction.CreateRequested(CalendarItemType.TASK))
        viewModel.onAction(CalendarAction.EditorTitleChanged("File report"))
        viewModel.onAction(CalendarAction.EditorProgressChanged("in-process"))
        viewModel.onAction(CalendarAction.SaveEditor)
        advanceUntilIdle()

        assertEquals("File report", repository.createdDraft?.title)
        assertEquals(CalendarItemType.TASK, repository.createdDraft?.type)
        assertEquals("in-process", repository.createdDraft?.progress)
        assertNull(viewModel.state.value.editor)
    }

    @Test
    fun `recurring edit waits for scope then updates this and following`() = runTest(dispatcher) {
        val repository = FakeCalendarRepository()
        val viewModel = connectedViewModel(repository)
        val event =
            previewCalendarState().events.first().copy(
                recurrence =
                    CalendarRecurrenceRule(
                        frequency = CalendarRecurrenceFrequency.WEEKLY,
                        count = 6,
                    ),
            )

        viewModel.onAction(CalendarAction.EditRequested(event))
        viewModel.onAction(CalendarAction.EditorTitleChanged("Future stand-up"))
        viewModel.onAction(CalendarAction.SaveEditor)

        assertNotNull(viewModel.state.value.scopeRequest)
        assertNull(repository.updatedScope)

        viewModel.onAction(CalendarAction.ScopeSelected(RecurrenceEditScope.THIS_AND_FUTURE))
        advanceUntilIdle()

        assertEquals(RecurrenceEditScope.THIS_AND_FUTURE, repository.updatedScope)
        assertEquals("Future stand-up", repository.updatedDraft?.title)
        assertEquals(6, repository.updatedDraft?.recurrence?.count)
        assertNull(viewModel.state.value.editor)
    }

    @Test
    fun `RSVP resolves the current participant and import keeps account-qualified calendar`() =
        runTest(dispatcher) {
            val repository = FakeCalendarRepository()
            val viewModel = connectedViewModel(repository)
            val event =
                previewCalendarState().events.first().copy(
                    participants =
                        listOf(
                            CalendarParticipant(
                                id = "participant/me",
                                email = "me@example.com",
                                isCurrentUser = true,
                            ),
                        ),
                )
            val calendar = CalendarKey("acc-shared", "team")
            val bytes = "BEGIN:VCALENDAR\r\nEND:VCALENDAR".toByteArray()

            viewModel.onAction(
                CalendarAction.RsvpRequested(
                    event,
                    CalendarParticipationStatus.ACCEPTED,
                ),
            )
            viewModel.onAction(CalendarAction.ImportSelected(bytes, calendar))
            advanceUntilIdle()

            assertEquals("participant/me", repository.rsvpParticipantId)
            assertEquals(calendar, repository.importedCalendar)
            assertFalse(repository.importedBytes?.isEmpty() ?: true)
        }

    private fun TestScope.connectedViewModel(
        repository: FakeCalendarRepository,
    ): CalendarViewModel {
        repository.calendars.value =
            listOf(
                Calendar(
                    key = CalendarKey("acc-1", "personal"),
                    name = "Personal",
                    mayWrite = true,
                ),
            )
        val viewModel =
            CalendarViewModel(
                FakeCalendarSessionManager(repository),
                FakeSettingsRepository(),
                Clock { NOW },
            )
        viewModel.onAction(CalendarAction.AccountChanged("local-account"))
        runCurrent()
        return viewModel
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
