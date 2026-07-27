package dev.kosslan.mail.feature.mail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.model.AccountSummary
import dev.kosslan.mail.core.model.ComposeMode
import dev.kosslan.mail.core.model.Mailbox
import dev.kosslan.mail.core.model.MailboxRights
import dev.kosslan.mail.core.model.UnifiedEmailSummary
import dev.kosslan.mail.core.ui.MailTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

abstract class MailCriticalFlowScenarios {
    abstract val composeRule: ComposeContentTestRule

    @Test
    fun inboxOpensTheSelectedConversation() {
        var state by mutableStateOf(previewInboxState())
        composeRule.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                MailTheme {
                    MailScreen(
                        state = state,
                        onAction = { action ->
                            if (action is MailAction.EmailSelected) {
                                state = previewThreadState()
                            }
                        },
                        onOpenMailboxes = {},
                    )
                }
            }
        }

        composeRule
            .onNodeWithText("Launch notes and the final checklist")
            .performClick()

        composeRule
            .onNodeWithText("Alice Morgan")
            .assertIsDisplayed()
    }

    @Test
    fun inboxMailboxesControlOpensTheNavigationPage() {
        var opened = false
        composeRule.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                MailTheme {
                    MailScreen(
                        state = previewInboxState(),
                        onAction = {},
                        onOpenMailboxes = { opened = true },
                    )
                }
            }
        }

        composeRule.onNodeWithContentDescription("Mailboxes").performClick()

        assertEquals(true, opened)
    }

    @Test
    fun threadReplyActionStartsAReplyDraft() {
        var request: ComposeRequest? = null
        composeRule.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                MailTheme {
                    MailScreen(
                        state = previewThreadState(),
                        onAction = {},
                        onOpenMailboxes = {},
                        onCompose = { request = it },
                    )
                }
            }
        }

        composeRule.onNodeWithContentDescription("Reply").performClick()

        assertEquals(ComposeMode.REPLY, request?.mode)
        assertEquals("e1", request?.source?.summary?.id)
    }

    @Test
    fun swipeDeleteRemovesTheMessageAndArchiveSwipeDoesNothing() {
        var state by mutableStateOf(previewInboxState())
        composeRule.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                MailTheme {
                    MailScreen(
                        state = state,
                        onAction = { action ->
                            if (action is MailAction.DeleteEmail) {
                                state =
                                    state.copy(
                                        page =
                                            state.page.copy(
                                                emails =
                                                    state.page.emails.filterNot {
                                                        it.id == action.emailId
                                                    },
                                            ),
                                    )
                            }
                        },
                        onOpenMailboxes = {},
                    )
                }
            }
        }

        // The old archive gesture is gone: a start-to-end swipe is inert.
        composeRule.onNodeWithTag("email_row_e1").performTouchInput { swipeRight() }
        composeRule.runOnIdle {
            assertEquals(listOf("e1", "e2", "e3"), state.page.emails.map { it.id })
        }

        composeRule.onNodeWithTag("email_row_e1").performTouchInput { swipeLeft() }

        composeRule
            .onAllNodesWithText("Launch notes and the final checklist")
            .assertCountEquals(0)
        composeRule.runOnIdle {
            assertEquals(listOf("e2", "e3"), state.page.emails.map { it.id })
        }
    }

    @Test
    fun offlineInboxKeepsCachedMailVisible() {
        composeRule.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                MailTheme {
                    MailScreen(previewOfflineInboxState(), {}, {})
                }
            }
        }

        composeRule
            .onNodeWithText("Offline — changes will sync when you reconnect")
            .assertIsDisplayed()
        composeRule
            .onNodeWithText("Launch notes and the final checklist")
            .assertIsDisplayed()
    }

    @Test
    fun unifiedInboxIdentifiesTheAccountSelectedForAMessage() {
        var selected: UnifiedEmailSummary? = null
        composeRule.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                MailTheme {
                    UnifiedInboxScreen(
                        state = previewUnifiedInboxState(),
                        onOpenMailboxes = {},
                        onRefresh = {},
                        onEmailSelect = { selected = it },
                        onDismissError = {},
                        onSearchChange = {},
                        onFilterSelect = {},
                        onCompose = {},
                    )
                }
            }
        }

        composeRule
            .onAllNodesWithText("Personal · person@example.com")[0]
            .assertIsDisplayed()
        composeRule.onNodeWithText("Launch notes and the final checklist").performClick()

        assertEquals("personal", selected?.accountId)
    }

    @Test
    fun mailboxesPageOpensAnotherAccountsMailboxDirectly() {
        var opened: Pair<String, String>? = null
        composeRule.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                MailTheme {
                    MailboxNavigationScreen(
                        state = previewInboxState(),
                        accounts =
                            listOf(
                                testAccount("personal", "Personal"),
                                testAccount("work", "Work"),
                            ),
                        accountMailboxes =
                            mapOf(
                                "personal" to previewInboxState().mailboxes,
                                "work" to listOf(testMailbox("work-inbox", "Work inbox")),
                            ),
                        activeAccountId = "personal",
                        unifiedSelected = false,
                        onBack = {},
                        onMailboxSelect = {},
                        onAccountMailboxSelect = { accountId, mailboxId ->
                            opened = accountId to mailboxId
                        },
                        navigation = MailNavigationActions(),
                    )
                }
            }
        }

        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Work inbox"))
        composeRule.onNodeWithText("Work inbox").performClick()

        assertEquals("work" to "work-inbox", opened)
    }

    @Test
    fun threadBackReturnsToUnifiedWhenOpenedFromIt() {
        var returnedToUnified = false
        var backToInbox = false
        composeRule.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                MailTheme {
                    MailScreen(
                        state = previewThreadState(),
                        onAction = { action ->
                            if (action == MailAction.BackToInbox) backToInbox = true
                        },
                        onOpenMailboxes = {},
                        onThreadExit = { returnedToUnified = true },
                    )
                }
            }
        }

        composeRule.onNodeWithContentDescription("Back").performClick()

        assertTrue(returnedToUnified)
        assertFalse(backToInbox)
    }

    @Test
    fun mailboxesPageShowsAppDestinations() {
        composeRule.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                MailTheme {
                    MailboxNavigationScreen(
                        state = previewInboxState(),
                        accounts = listOf(testAccount("personal", "Personal")),
                        accountMailboxes = mapOf("personal" to previewInboxState().mailboxes),
                        activeAccountId = "personal",
                        unifiedSelected = false,
                        onBack = {},
                        onMailboxSelect = {},
                        onAccountMailboxSelect = { _, _ -> },
                        navigation = MailNavigationActions(),
                    )
                }
            }
        }

        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Calendar"))
        composeRule.onNodeWithText("Calendar").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Contacts"))
        composeRule.onNodeWithText("Contacts").assertIsDisplayed()
        composeRule.onAllNodesWithText("Files").assertCountEquals(0)
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Settings"))
        composeRule.onNodeWithText("Settings").assertIsDisplayed()
    }

    @Test
    fun composeAutosaveRestoresAfterScreenRecreation() {
        var savedDraft = checkNotNull(previewComposeState().draft)
        var state by mutableStateOf(previewComposeState())
        composeRule.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                MailTheme {
                    ComposeScreen(
                        state = state,
                        onAction = { action ->
                            if (action is ComposeAction.SubjectChanged) {
                                savedDraft = savedDraft.copy(subject = action.value)
                                state = state.copy(draft = savedDraft)
                            }
                        },
                        onBack = {},
                    )
                }
            }
        }

        composeRule.onNodeWithText("Project update").performTextReplacement("Recovered draft")
        state = previewComposeState().copy(draft = savedDraft)

        composeRule.onNodeWithText("Recovered draft").assertIsDisplayed()
    }

    @Test
    fun composeKeepsAddressFieldsVisibleWhileBodyScrolls() {
        composeRule.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                MailTheme {
                    Box(Modifier.size(width = 360.dp, height = 480.dp)) {
                        ComposeScreen(
                            state = previewComposeState(),
                            onAction = {},
                            onBack = {},
                        )
                    }
                }
            }
        }

        composeRule
            .onNodeWithTag(COMPOSE_BODY_SCROLL_TEST_TAG)
            .performTouchInput { swipeUp() }

        composeRule.onNodeWithText("To").assertIsDisplayed()
        composeRule.onNodeWithText("From").assertIsDisplayed()
        composeRule.onNodeWithText("Project update").assertIsDisplayed()
    }
}

private fun testAccount(id: String, displayName: String): AccountSummary = AccountSummary(
    id = id,
    serverUrl = "https://mail.example.com",
    username = "$id@example.com",
    displayName = displayName,
    email = "$id@example.com",
    lastLoginAtEpochMillis = 1L,
    isConnected = true,
    hasError = false,
)

private fun testMailbox(id: String, name: String): Mailbox = Mailbox(
    id = id,
    name = name,
    parentId = null,
    role = "inbox",
    sortOrder = 0,
    totalEmails = 0,
    unreadEmails = 0,
    totalThreads = 0,
    unreadThreads = 0,
    myRights = MailboxRights(mayReadItems = true),
    isSubscribed = true,
)
