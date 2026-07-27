package dev.kosslan.mail.feature.contacts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import dev.kosslan.mail.core.ui.MailTheme
import org.junit.Rule
import org.junit.Test

class ContactsScreenPaparazziTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)

    @Test
    fun `contacts light`() {
        paparazzi.snapshot {
            SnapshotContacts(darkTheme = false)
        }
    }

    @Test
    fun `contacts dark`() {
        paparazzi.snapshot {
            SnapshotContacts(darkTheme = true)
        }
    }
}

class ContactsScreenLargeFontPaparazziTest {
    @get:Rule
    val paparazzi =
        Paparazzi(
            deviceConfig = DeviceConfig.PIXEL_5.copy(fontScale = 1.5f),
        )

    @Test
    fun `contacts light large font`() {
        paparazzi.snapshot {
            SnapshotContacts(darkTheme = false)
        }
    }

    @Test
    fun `contacts dark large font`() {
        paparazzi.snapshot {
            SnapshotContacts(darkTheme = true)
        }
    }
}

@Composable
private fun SnapshotContacts(darkTheme: Boolean) {
    CompositionLocalProvider(LocalInspectionMode provides true) {
        MailTheme(darkTheme = darkTheme) {
            ContactsScreen(previewContactsState(), {}, {})
        }
    }
}
