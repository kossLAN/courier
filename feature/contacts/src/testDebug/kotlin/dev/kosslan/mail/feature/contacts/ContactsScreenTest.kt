package dev.kosslan.mail.feature.contacts

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import dev.kosslan.mail.core.ui.MailTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ContactsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `top level contacts has a visible route back to app navigation`() {
        var navigatedBack = false
        compose.setContent {
            MailTheme {
                ContactsScreen(
                    state = previewContactsState(),
                    onAction = {},
                    onBack = { navigatedBack = true },
                )
            }
        }

        compose
            .onNodeWithContentDescription("Back to app navigation")
            .assertIsDisplayed()
            .performClick()
        assertTrue(navigatedBack)
    }

    @Test
    fun `search filters the cached contact list`() {
        var state by mutableStateOf(previewContactsState())
        compose.setContent {
            MailTheme {
                ContactsScreen(
                    state = state,
                    onAction = { action ->
                        if (action is ContactsAction.SearchChanged) {
                            state = state.copy(query = action.value)
                        }
                    },
                    onBack = {},
                )
            }
        }

        compose.onNodeWithText("Ada Lovelace").assertExists()
        compose.onNodeWithText("Search contacts").performTextInput("Release")
        compose.waitForIdle()
        compose.onNodeWithText("Ada Lovelace").assertDoesNotExist()
        compose.onNodeWithText("Release team").assertExists()
    }
}
