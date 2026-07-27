package dev.kosslan.mail.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import dev.kosslan.mail.core.model.AccountRegistryState
import dev.kosslan.mail.core.model.AccountSummary
import dev.kosslan.mail.core.model.AppSettings
import dev.kosslan.mail.core.ui.MailTheme
import org.junit.Rule
import org.junit.Test

class PreferenceSettingsPaparazziTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)

    @Test
    fun `preference panes light`() {
        snapshotPanes(darkTheme = false)
    }

    @Test
    fun `preference panes dark`() {
        snapshotPanes(darkTheme = true)
    }

    private fun snapshotPanes(darkTheme: Boolean) {
        paparazzi.snapshot(name = "hub") {
            SnapshotSettingsPane(pane = null, darkTheme = darkTheme)
        }
        SettingsPane.entries
            .filterNot { it == SettingsPane.FILTERS || it == SettingsPane.SECURITY }
            .forEach { pane ->
                paparazzi.snapshot(name = pane.name.lowercase()) {
                    SnapshotSettingsPane(pane = pane, darkTheme = darkTheme)
                }
            }
    }
}

class SettingsHubLargeFontPaparazziTest {
    @get:Rule
    val paparazzi =
        Paparazzi(
            deviceConfig = DeviceConfig.PIXEL_5.copy(fontScale = 1.5f),
        )

    @Test
    fun `settings hub light large font`() {
        paparazzi.snapshot {
            SnapshotSettingsPane(pane = null, darkTheme = false)
        }
    }

    @Test
    fun `settings hub dark large font`() {
        paparazzi.snapshot {
            SnapshotSettingsPane(pane = null, darkTheme = true)
        }
    }
}

@Composable
internal fun SnapshotSettingsPane(pane: SettingsPane?, darkTheme: Boolean) {
    CompositionLocalProvider(LocalInspectionMode provides true) {
        MailTheme(darkTheme = darkTheme) {
            val settings = AppSettings()
            SnapshotSettingsPaneContent(pane, settings)
        }
    }
}

@Composable
private fun SnapshotSettingsPaneContent(pane: SettingsPane?, settings: AppSettings) {
    when (pane) {
        null -> SettingsScreen(onBack = {}, onOpenPane = {})
        SettingsPane.GENERAL -> GeneralSettingsPane(settings, {}, {})
        SettingsPane.NOTIFICATIONS -> NotificationSettingsPane(settings, {}, {})
        SettingsPane.CALENDAR -> CalendarSettingsPane(settings, {}, {})
        SettingsPane.APPEARANCE -> AppearanceSettingsPane(settings, {}, {})
        SettingsPane.LAYOUT -> LayoutSettingsPane(settings, {}, {})
        SettingsPane.READING -> ReadingSettingsPane(settings, {}, {})
        SettingsPane.COMPOSING -> ComposingSettingsPane(settings, {}, {})
        SettingsPane.DOWNLOADS -> DownloadsSettingsPane(settings, {}, {})
        else -> SnapshotSecondarySettingsPane(pane, settings)
    }
}

@Composable
private fun SnapshotSecondarySettingsPane(pane: SettingsPane, settings: AppSettings) {
    when (pane) {
        SettingsPane.CONTENT_SENDERS -> ContentSendersSettingsPane(settings, {}, {})

        SettingsPane.ABOUT_DATA -> AboutDataSettingsPane(onBack = {})

        SettingsPane.ACCOUNTS ->
            AccountsSettingsScreen(
                state = sampleAccountsState(),
                onBack = {},
                onAddAccount = {},
                onRemoveAccount = {},
                onDismissError = {},
            )

        else -> Unit
    }
}

private fun sampleAccountsState(): AccountsSettingsUiState {
    val account =
        AccountSummary(
            id = "account-1",
            serverUrl = "https://mail.example.com",
            username = "sample",
            displayName = "Sample Account",
            email = "sample@example.com",
            lastLoginAtEpochMillis = 0L,
            isConnected = true,
            hasError = false,
        )
    return AccountsSettingsUiState(
        registry =
            AccountRegistryState(
                accounts = listOf(account),
                activeAccountId = account.id,
                defaultAccountId = account.id,
            ),
    )
}
