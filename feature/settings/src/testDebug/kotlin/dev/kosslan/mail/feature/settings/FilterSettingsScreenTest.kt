package dev.kosslan.mail.feature.settings

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.kosslan.mail.core.ui.MailTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FilterSettingsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `switches between visual and raw editors`() {
        var state by mutableStateOf(filterPreviewState())
        compose.setContent {
            MailTheme {
                FilterSettingsScreen(
                    state = state,
                    snackbarHostState = SnackbarHostState(),
                    onBack = {},
                    onAction = { action ->
                        if (action is FilterSettingsAction.EditorChanged) {
                            state = state.copy(useRawEditor = action.useRawEditor)
                        }
                    },
                )
            }
        }

        compose.onNodeWithText("Project mail").assertExists()
        compose.onNodeWithText("Raw Sieve").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Sieve script").assertExists()
        compose.onNodeWithText("Validate").assertExists()
        compose.onNodeWithText("Project mail").assertDoesNotExist()
    }
}
