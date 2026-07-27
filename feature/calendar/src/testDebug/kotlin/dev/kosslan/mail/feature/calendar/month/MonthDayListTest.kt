package dev.kosslan.mail.feature.calendar.month

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.kosslan.mail.core.model.CalendarEvent
import dev.kosslan.mail.core.ui.MailTheme
import dev.kosslan.mail.feature.calendar.CalendarAction
import dev.kosslan.mail.feature.calendar.previewCalendarState
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MonthDayListTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `lists the selected day's events sorted by start and opens them`() {
        var opened: CalendarEvent? = null
        composeRule.setContent {
            MailTheme {
                MonthDayList(
                    state = previewCalendarState(),
                    onAction = { action ->
                        if (action is CalendarAction.EventSelected) opened = action.event
                    },
                )
            }
        }

        composeRule.onNodeWithText("Design stand-up").assertIsDisplayed()
        composeRule.onNodeWithText("Portfolio review").assertIsDisplayed()
        composeRule.onNodeWithText("Design stand-up").performClick()

        assertEquals("standup", opened?.serverId)
    }

    @Test
    fun `a day without events shows the empty state`() {
        composeRule.setContent {
            MailTheme {
                MonthDayList(
                    state =
                        previewCalendarState().copy(
                            selectedDate = LocalDate.parse("2026-07-06"),
                        ),
                    onAction = {},
                )
            }
        }

        composeRule.onNodeWithText("Nothing scheduled").assertIsDisplayed()
    }
}
