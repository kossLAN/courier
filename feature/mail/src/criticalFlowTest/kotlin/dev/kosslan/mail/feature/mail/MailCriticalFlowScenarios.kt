package dev.kosslan.mail.feature.mail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import dev.kosslan.mail.core.model.AccountSummary
import dev.kosslan.mail.core.model.ComposeMode
import dev.kosslan.mail.core.model.EmailKey
import dev.kosslan.mail.core.model.Mailbox
import dev.kosslan.mail.core.model.MailboxDrawerWidth
import dev.kosslan.mail.core.model.MailboxRights
import dev.kosslan.mail.core.ui.MailTheme
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

abstract class MailCriticalFlowScenarios {
    abstract val composeRule: ComposeContentTestRule

    /**
     * Presses back on the host activity's dispatcher and lets the drawer
     * animation settle. `BackHandler` resolves its dispatcher from the
     * composition rather than any owner a test can inject, so back has to be
     * driven through a real activity.
     */
    abstract fun pressBack()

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
    fun inboxMailboxesControlOpensTheDrawer() {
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

    // Full swipes run each direction's configured primary action: the default
    // rightward swipe toggles read state, the default leftward swipe deletes.
    @Test
    fun fullSwipesRunTheConfiguredPrimaryActions() {
        var state by mutableStateOf(previewInboxState())
        val actions = mutableListOf<MailAction>()
        composeRule.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                MailTheme {
                    MailScreen(
                        state = state,
                        onAction = { action ->
                            actions += action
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

        // e1 starts unread, so the read-toggle swipe marks it read. The swipe
        // starts just past the drawer's edge strip, which rows leave alone,
        // and crosses enough of the row to count as a full swipe.
        composeRule.onNodeWithTag("email_row_e1").performTouchInput {
            swipeRight(startX = left + (right - left) * ROW_SWIPE_START_FRACTION, endX = right)
        }
        composeRule.runOnIdle {
            assertTrue(actions.any { it is MailAction.MarkRead && it.email.id == "e1" })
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

    // A partial swipe stops revealed instead of acting; the uncovered button
    // then runs its action on tap.
    @Test
    fun partialSwipeRevealsTappableActionButtons() {
        var deleted: EmailKey? = null
        composeRule.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                MailTheme {
                    MailScreen(
                        state = previewInboxState(),
                        onAction = { action ->
                            if (action is MailAction.DeleteEmail) deleted = action.email
                        },
                        onOpenMailboxes = {},
                    )
                }
            }
        }

        composeRule.onNodeWithTag("email_row_e2").performTouchInput {
            swipeLeft(startX = centerX, endX = centerX - 120f)
        }
        composeRule.runOnIdle { assertEquals(null, deleted) }
        composeRule.onNodeWithContentDescription("Delete").performClick()

        composeRule.runOnIdle { assertEquals("e2", deleted?.id) }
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
    fun mailboxDrawerOpensAnotherAccountsMailboxDirectly() {
        var opened: Pair<String, String>? = null
        composeRule.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                MailTheme {
                    MailboxDrawerContent(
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
                        onClose = {},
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
    fun mailboxDrawerShowsAppDestinations() {
        composeRule.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                MailTheme {
                    MailboxDrawerContent(
                        accounts = listOf(testAccount("personal", "Personal")),
                        accountMailboxes = mapOf("personal" to previewInboxState().mailboxes),
                        onClose = {},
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

    // The drawer opens from the start edge like a classic DrawerLayout; the
    // Initial-pass claim must beat the rows' own swipe actions underneath.
    @Test
    fun edgeSwipeOpensTheMailboxDrawerFromTheMessageList() {
        composeRule.setContent { MailSurfaceUnderTest(previewInboxState()) }

        composeRule.onNodeWithText("Mailboxes").assertIsNotDisplayed()
        composeRule.onRoot().performTouchInput { swipeRight(startX = 2f, endX = centerX) }

        composeRule.onNodeWithText("Mailboxes").assertIsDisplayed()
    }

    // Back deliberately ignores the drawer: closing belongs to the scrim and
    // to swipes. This must outrank the drawer's own predictive-back handling.
    @Test
    fun backDoesNotCloseTheOpenMailboxDrawer() {
        composeRule.setContent { MailSurfaceUnderTest(previewInboxState()) }

        composeRule.onNodeWithContentDescription("Mailboxes").performClick()
        composeRule.onNodeWithText("Mailboxes").assertIsDisplayed()
        pressBack()

        composeRule.onNodeWithText("Mailboxes").assertIsDisplayed()
    }

    @Test
    fun tapOutsideTheOpenMailboxDrawerClosesIt() {
        composeRule.setContent { MailSurfaceUnderTest(previewInboxState()) }

        composeRule.onNodeWithContentDescription("Mailboxes").performClick()
        composeRule.onNodeWithText("Mailboxes").assertIsDisplayed()
        composeRule.onRoot().performTouchInput { click(Offset(right - 10f, centerY)) }

        composeRule.onNodeWithText("Mailboxes").assertIsNotDisplayed()
    }

    // Material's own ModalDrawerSheet clamps itself to 360dp, so the drawer
    // sizes its content directly. These pin that the configured fraction
    // actually survives the drawer's measurement.
    @Test
    fun mailboxDrawerCoversThreeQuartersAtThePartialWidth() {
        composeRule.setContent {
            MailSurfaceUnderTest(previewInboxState(), width = MailboxDrawerWidth.PARTIAL)
        }
        composeRule.onNodeWithContentDescription("Mailboxes").performClick()

        assertEquals(0.75f, composeRule.openDrawerWidthFraction(), WIDTH_TOLERANCE)
    }

    @Test
    fun mailboxDrawerCoversTheScreenAtTheFullWidth() {
        composeRule.setContent {
            MailSurfaceUnderTest(previewInboxState(), width = MailboxDrawerWidth.FULL)
        }
        composeRule.onNodeWithContentDescription("Mailboxes").performClick()

        assertEquals(1f, composeRule.openDrawerWidthFraction(), WIDTH_TOLERANCE)
    }

    // Leaving a conversation is the lower rung: it returns to the list rather
    // than skipping straight to the drawer.
    @Test
    fun backFromAThreadReturnsToTheListWithoutOpeningTheDrawer() {
        var backToInbox = false
        composeRule.setContent {
            MailSurfaceUnderTest(previewThreadState()) { action ->
                if (action == MailAction.BackToInbox) backToInbox = true
            }
        }

        pressBack()

        composeRule.runOnIdle { assertTrue(backToInbox) }
        composeRule.onNodeWithText("Mailboxes").assertIsNotDisplayed()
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

/** The open drawer's share of the screen width. */
private fun ComposeContentTestRule.openDrawerWidthFraction(): Float {
    val root = onRoot().getUnclippedBoundsInRoot().width.value
    val drawer = onNodeWithTag(MAILBOX_DRAWER_TEST_TAG).getUnclippedBoundsInRoot().width.value
    return drawer / root
}

/** The mail surface under the app drawer, mirroring the production layering. */
@Composable
private fun MailSurfaceUnderTest(
    state: MailUiState,
    width: MailboxDrawerWidth = MailboxDrawerWidth.PARTIAL,
    onAction: (MailAction) -> Unit = {},
) {
    CompositionLocalProvider(LocalInspectionMode provides true) {
        MailTheme {
            val drawerState = rememberDrawerState(DrawerValue.Closed)
            val scope = rememberCoroutineScope()
            AppNavigationDrawerScaffold(
                accounts = listOf(testAccount("personal", "Personal")),
                accountMailboxes = mapOf("personal" to previewInboxState().mailboxes),
                navigation = MailNavigationActions(),
                drawerWidth = width,
                onMailboxSelect = { _, _ -> },
                drawerState = drawerState,
            ) {
                MailSurface(
                    state = state,
                    onAction = onAction,
                    onCompose = {},
                    onOpenSendQueue = {},
                    onOpenDrafts = {},
                    undoDraftId = null,
                    onCancelQueuedSend = {},
                    onDismissQueuedSend = {},
                    onOpenDrawer = { scope.launch { drawerState.open() } },
                )
            }
        }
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

/** Rounding to whole pixels moves the measured fraction by a hair. */
private const val WIDTH_TOLERANCE = 0.01f

/** Past the drawer edge strip, but early enough to cross the full-swipe bar. */
private const val ROW_SWIPE_START_FRACTION = 0.15f
