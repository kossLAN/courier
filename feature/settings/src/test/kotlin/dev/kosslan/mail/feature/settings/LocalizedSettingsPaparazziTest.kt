package dev.kosslan.mail.feature.settings

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test

class GermanSettingsPaparazziTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "de"))

    @Test
    fun `settings hub and language pane fit in German`() {
        paparazzi.snapshot(name = "hub") {
            SnapshotSettingsPane(pane = null, darkTheme = false)
        }
        paparazzi.snapshot(name = "language") {
            SnapshotSettingsPane(pane = SettingsPane.GENERAL, darkTheme = false)
        }
    }
}

class JapaneseSettingsPaparazziTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "ja"))

    @Test
    fun `settings hub and language pane fit in Japanese`() {
        paparazzi.snapshot(name = "hub") {
            SnapshotSettingsPane(pane = null, darkTheme = false)
        }
        paparazzi.snapshot(name = "language") {
            SnapshotSettingsPane(pane = SettingsPane.GENERAL, darkTheme = false)
        }
    }
}
