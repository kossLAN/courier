package dev.kosslan.mail.feature.settings

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import dev.kosslan.mail.core.data.security.CreatedSecurityCredential
import dev.kosslan.mail.core.data.security.SecurityCredentialKind
import dev.kosslan.mail.core.ui.MailTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AccountSecurityScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `unsupported server shows a capability notice without security controls`() {
        compose.setContent {
            MailTheme {
                AccountSecurityScreen(
                    state = AccountSecurityUiState(isSupported = false),
                    snackbarHostState = SnackbarHostState(),
                    onBack = {},
                    onOpenAuthenticator = {},
                    onAction = {},
                )
            }
        }

        compose.onNodeWithText("Account security is unavailable").assertExists()
        compose.onNodeWithText("Change password").assertDoesNotExist()
        compose.onNodeWithText("Create API key").assertDoesNotExist()
    }

    @Test
    fun `created credential secret is presented in a one-time dialog`() {
        compose.setContent {
            MailTheme {
                AccountSecurityScreen(
                    state =
                        AccountSecurityUiState(
                            username = "ada@example.com",
                            createdCredential =
                                CreatedSecurityCredential("key-1", "one-time-secret"),
                            createdCredentialKind = SecurityCredentialKind.API_KEY,
                        ),
                    snackbarHostState = SnackbarHostState(),
                    onBack = {},
                    onOpenAuthenticator = {},
                    onAction = {},
                )
            }
        }

        compose.onNodeWithText("API key created").assertExists()
        compose.onNodeWithText("one-time-secret").assertExists()
        compose.onNodeWithText(
            "Copy this secret now. Stalwart will not show it again.",
        ).assertExists()
    }
}
