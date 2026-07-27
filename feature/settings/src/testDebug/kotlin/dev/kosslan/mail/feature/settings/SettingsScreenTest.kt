package dev.kosslan.mail.feature.settings

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.kosslan.mail.core.model.AppSettings
import dev.kosslan.mail.core.model.ThemeMode
import dev.kosslan.mail.core.ui.MailTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `settings hub opens a selected material preference pane`() {
        var opened: SettingsPane? = null
        compose.setContent {
            MailTheme {
                SettingsScreen(onBack = {}, onOpenPane = { opened = it })
            }
        }

        compose.onNodeWithText("Language & inbox").performClick()

        assertEquals(SettingsPane.GENERAL, opened)
    }

    @Test
    fun `appearance pane emits a persisted theme mutation`() {
        var mutation: SettingsMutation? = null
        compose.setContent {
            MailTheme {
                AppearanceSettingsPane(
                    settings = AppSettings(),
                    onBack = {},
                    onApply = { mutation = it },
                )
            }
        }

        compose.onNodeWithText("Dark").performClick()

        assertTrue(mutation is SettingsMutation.Appearance)
        assertEquals(
            ThemeMode.DARK,
            (mutation as SettingsMutation.Appearance).value.theme,
        )
    }
}
