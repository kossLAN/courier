package dev.kosslan.mail.feature.auth

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import dev.kosslan.mail.core.model.AccountSummary
import dev.kosslan.mail.core.ui.MailTheme
import org.junit.Assert.assertEquals
import org.junit.Test

abstract class AuthCriticalFlowScenarios {
    abstract val composeRule: ComposeContentTestRule

    @Test
    fun passwordLoginReachesConnectedAccountState() {
        var submittedState: AuthUiState? = null
        var state by mutableStateOf(AuthUiState())
        composeRule.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                MailTheme {
                    AuthScreen(
                        state = state,
                        onAction = { action ->
                            state =
                                when (action) {
                                    is AuthAction.ServerUrlChanged ->
                                        state.copy(serverUrl = action.value)

                                    is AuthAction.UsernameChanged ->
                                        state.copy(username = action.value)

                                    is AuthAction.PasswordChanged ->
                                        state.copy(password = action.value)

                                    AuthAction.SignInWithPassword -> {
                                        submittedState = state
                                        state.copy(connectedAccount = connectedAccount())
                                    }

                                    else -> state
                                }
                        },
                    )
                }
            }
        }

        val textFields = composeRule.onAllNodes(hasSetTextAction())
        textFields[0].performTextReplacement("https://mail.example.com")
        textFields[1].performTextReplacement("person@example.com")
        textFields[2].performTextReplacement("secret")
        composeRule
            .onNodeWithText("Sign in with password")
            .performScrollTo()
            .performClick()

        composeRule.runOnIdle {
            assertEquals("https://mail.example.com", submittedState?.serverUrl)
            assertEquals("person@example.com", submittedState?.username)
            assertEquals("secret", submittedState?.password)
        }
        composeRule.onNodeWithText("Connected").assertIsDisplayed()
        composeRule.onNodeWithText("Signed in as person@example.com").assertIsDisplayed()
    }
}

private fun connectedAccount(): AccountSummary = AccountSummary(
    id = "person@example.com@mail.example.com",
    serverUrl = "https://mail.example.com",
    username = "person@example.com",
    displayName = "Person",
    email = "person@example.com",
    lastLoginAtEpochMillis = 1L,
    isConnected = true,
    hasError = false,
)
