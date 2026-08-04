package dev.kosslan.mail.feature.calendar

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.model.CalendarEventDraft
import dev.kosslan.mail.core.model.CalendarItemType
import dev.kosslan.mail.core.model.CalendarRecurrenceFrequency
import dev.kosslan.mail.core.ui.MailTheme
import dev.kosslan.mail.feature.calendar.editor.CalendarEditorDialog
import dev.kosslan.mail.feature.calendar.editor.EditorDraftResult
import dev.kosslan.mail.feature.calendar.editor.newCalendarEditor
import dev.kosslan.mail.feature.calendar.editor.toDraft
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CalendarScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `top level calendar has a visible route back to app navigation`() {
        var navigatedBack = false
        composeRule.setContent {
            MailTheme {
                CalendarScreen(
                    state = previewCalendarState(),
                    today = PREVIEW_TODAY,
                    onAction = {},
                    onBack = { navigatedBack = true },
                )
            }
        }

        composeRule
            .onNodeWithContentDescription("Back to app navigation")
            .assertIsDisplayed()
            .performClick()
        assertTrue(navigatedBack)
    }

    @Test
    fun `calendars sheet lists account calendars and toggles visibility`() {
        var toggled: CalendarAction.CalendarVisibilityChanged? = null
        composeRule.setContent {
            MailTheme {
                CalendarScreen(
                    state = previewCalendarState(),
                    today = PREVIEW_TODAY,
                    onAction = { action ->
                        if (action is CalendarAction.CalendarVisibilityChanged) {
                            toggled = action
                        }
                    },
                    onBack = {},
                )
            }
        }

        composeRule.onNodeWithContentDescription("Show calendars").performClick()
        composeRule.onNodeWithText("My calendars").assertIsDisplayed()
        composeRule.onNodeWithText("Personal").assertIsDisplayed()
        composeRule
            .onNode(hasScrollAction() and hasAnyDescendant(hasText("My calendars")))
            .performScrollToNode(hasText("Design team"))
        composeRule.onNodeWithText("Design team").assertExists()
        composeRule.onNodeWithText("Personal").performClick()
        assertEquals(false, toggled?.visible)
    }

    @Test
    fun `tapping a month day selects it`() {
        var selected: LocalDate? = null
        composeRule.setContent {
            MailTheme {
                CalendarScreen(
                    state = previewCalendarState(),
                    today = PREVIEW_TODAY,
                    onAction = { action ->
                        if (action is CalendarAction.DateSelected) selected = action.date
                    },
                    onBack = {},
                )
            }
        }

        composeRule.onNodeWithText("24").performClick()
        assertEquals(LocalDate.of(2026, 7, 24), selected)
    }

    @Test
    fun `title opens the year overview and a mini month returns to the grid`() {
        var latest: CalendarUiState? = null
        composeRule.setContent {
            MailTheme {
                var state by remember { mutableStateOf(previewCalendarState()) }
                latest = state
                CalendarScreen(
                    state = state,
                    today = PREVIEW_TODAY,
                    onAction = { action ->
                        when (action) {
                            is CalendarAction.ViewSelected ->
                                state = state.copy(view = action.view)

                            is CalendarAction.DateActivated ->
                                state =
                                    state.copy(
                                        view = CalendarView.MONTH,
                                        selectedDate = action.date,
                                    )

                            else -> Unit
                        }
                        latest = state
                    },
                    onBack = {},
                )
            }
        }

        composeRule.onNodeWithText("July 2026").performClick()
        composeRule.onNodeWithContentDescription("March 2026").performClick()

        assertEquals(CalendarView.MONTH, latest?.view)
        // The day-of-month survives the year-overview hop, like pager swipes.
        assertEquals(LocalDate.of(2026, 3, 23), latest?.selectedDate)
    }

    @Test
    fun `long pressing a month day opens a prefilled editor`() {
        var created: CalendarAction.CreateRequested? = null
        composeRule.setContent {
            MailTheme {
                CalendarScreen(
                    state = previewCalendarState(),
                    today = PREVIEW_TODAY,
                    onAction = { action ->
                        if (action is CalendarAction.CreateRequested) created = action
                    },
                    onBack = {},
                )
            }
        }

        composeRule.onNodeWithText("24").performTouchInput { longClick() }
        assertEquals(LocalDateTime.of(2026, 7, 24, 9, 0), created?.start)
    }

    @Test
    fun `new event opens editor and submits entered title`() {
        var saved = false
        composeRule.setContent {
            MailTheme {
                var state by remember { mutableStateOf(previewCalendarState()) }
                val onAction: (CalendarAction) -> Unit = { action ->
                    when (action) {
                        is CalendarAction.CreateRequested ->
                            state =
                                state.copy(
                                    editor =
                                        newCalendarEditor(
                                            action.type,
                                            state.calendars.first().key,
                                            state.selectedDate,
                                        ),
                                )

                        is CalendarAction.EditorTitleChanged ->
                            state =
                                state.copy(
                                    editor = state.editor?.copy(title = action.value),
                                )

                        CalendarAction.SaveEditor -> saved = true

                        else -> Unit
                    }
                }
                CalendarScreen(state = state, today = PREVIEW_TODAY, onAction = onAction, onBack = {
                })
                state.editor?.let { editor ->
                    CalendarEditorDialog(editor, state.calendars, false, onAction)
                }
            }
        }

        composeRule.onNodeWithContentDescription("New event").performClick()
        composeRule.onNodeWithText("Title").performTextInput("Roadmap review")
        composeRule.onNodeWithText("Save").performClick()

        assertTrue(saved)
    }

    @Test
    fun `end picker confirms into a duration change`() {
        var duration: String? = null
        composeRule.setContent {
            MailTheme {
                CalendarEditorDialog(
                    editor =
                        newCalendarEditor(
                            type = CalendarItemType.EVENT,
                            calendar = previewCalendarState().calendars.first().key,
                            date = LocalDate.parse("2026-07-23"),
                        ),
                    calendars = previewCalendarState().calendars,
                    isSaving = false,
                    onAction = { action ->
                        if (action is CalendarAction.EditorDurationChanged) {
                            duration = action.value
                        }
                    },
                )
            }
        }

        composeRule.onNodeWithText("Ends").performClick()
        composeRule.onNodeWithText("OK").performClick()
        assertEquals("60", duration)
    }

    @Test
    fun `custom weekly recurrence can end after a chosen occurrence count`() {
        var savedDraft: CalendarEventDraft? = null
        composeRule.setContent {
            MailTheme {
                var editor by remember {
                    mutableStateOf(
                        newCalendarEditor(
                            type = CalendarItemType.EVENT,
                            calendar = previewCalendarState().calendars.first().key,
                            date = LocalDate.parse("2026-07-23"),
                        ).copy(
                            title = "Planning",
                            recurrenceFrequency = CalendarRecurrenceFrequency.WEEKLY,
                            recurrenceEnd = CalendarRecurrenceEnd.AFTER,
                        ),
                    )
                }
                CalendarEditorDialog(
                    editor = editor,
                    calendars = previewCalendarState().calendars,
                    isSaving = false,
                    onAction = { action ->
                        when (action) {
                            is CalendarAction.EditorRecurrenceCountChanged ->
                                editor = editor.copy(recurrenceCount = action.value)

                            CalendarAction.SaveEditor ->
                                savedDraft =
                                    (editor.toDraft() as EditorDraftResult.Valid).draft

                            else -> Unit
                        }
                    },
                )
            }
        }

        composeRule.onNodeWithText("Mon").fetchSemanticsNode()
        val occurrenceCount = composeRule.onNodeWithContentDescription("Occurrences")
        occurrenceCount.performScrollTo()
        occurrenceCount.performTextClearance()
        occurrenceCount.performTextInput("8")
        composeRule.onNodeWithText("Save").performClick()

        assertEquals(CalendarRecurrenceFrequency.WEEKLY, savedDraft?.recurrence?.frequency)
        assertEquals(8, savedDraft?.recurrence?.count)
        assertEquals(setOf("th"), savedDraft?.recurrence?.weekDays)
    }
}
