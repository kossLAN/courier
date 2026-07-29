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
import dev.kosslan.mail.core.model.EmailKey
import dev.kosslan.mail.core.model.Mailbox
import dev.kosslan.mail.core.model.MailboxRights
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
                                                        it.key == action.email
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

    // The merged inbox is the ordinary message list, so a swipe has to reach
    // the account the row came from rather than whichever one is selected.
    @Test
    fun unifiedInboxSwipesOnTheAccountTheMessageCameFrom() {
        var deleted: EmailKey? = null
        val state = previewUnifiedInboxState()
        val work = state.page.emails.first {
            it.localAccountId !=
                state.page.emails[0].localAccountId
        }
        composeRule.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                MailTheme {
                    MailScreen(
                        state = state,
                        onAction = { action ->
                            if (action is MailAction.DeleteEmail) deleted = action.email
                        },
                        onOpenMailboxes = {},
                    )
                }
            }
        }

        composeRule.onNodeWithText("Unified inbox").assertIsDisplayed()
        composeRule.onAllNodesWithText("Personal · person@example.com").assertCountEquals(0)
        composeRule
            .onNodeWithTag("email_row_${work.id}")
            .performTouchInput { swipeLeft() }

        composeRule.runOnIdle { assertEquals(work.key, deleted) }
    }

    @Test
    fun mailboxesPageOpensAnotherAccountsMailboxDirectly() {
        var opened: Pair<String, String>? = null
        composeRule.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                MailTheme {
                    MailboxNavigationScreen(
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
                        onBack = {},
                        onMailboxSelect = { accountId, mailboxId ->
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

    // A conversation opened from the merged inbox lives inside it, so leaving
    // it returns to the merged list like any other mailbox.
    @Test
    fun threadBackReturnsToTheMessageList() {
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
                    )
                }
            }
        }

        composeRule.onNodeWithContentDescription("Back").performClick()

        assertTrue(backToInbox)
    }

    @Test
    fun mailboxesPageShowsAppDestinations() {
        composeRule.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                MailTheme {
                    MailboxNavigationScreen(
                        accounts = listOf(testAccount("personal", "Personal")),
                        accountMailboxes = mapOf("personal" to previewInboxState().mailboxes),
                        onBack = {},
                        onMailboxSelect = { _, _ -> },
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
