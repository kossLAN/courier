package dev.kosslan.mail.feature.auth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import dev.kosslan.mail.core.ui.MailTheme
import org.junit.Rule
import org.junit.Test

class AuthScreenPaparazziTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)

    @Test
    fun `auth light`() {
        paparazzi.snapshot {
            SnapshotAuth(darkTheme = false)
        }
    }

    @Test
    fun `auth dark`() {
        paparazzi.snapshot {
            SnapshotAuth(darkTheme = true)
        }
    }
}

class AuthScreenLargeFontPaparazziTest {
    @get:Rule
    val paparazzi =
        Paparazzi(
            deviceConfig = DeviceConfig.PIXEL_5.copy(fontScale = 1.5f),
        )

    @Test
    fun `auth light large font`() {
        paparazzi.snapshot {
            SnapshotAuth(darkTheme = false)
        }
    }

    @Test
    fun `auth dark large font`() {
        paparazzi.snapshot {
            SnapshotAuth(darkTheme = true)
        }
    }
}

@Composable
private fun SnapshotAuth(darkTheme: Boolean) {
    CompositionLocalProvider(LocalInspectionMode provides true) {
        MailTheme(darkTheme = darkTheme) {
            AuthScreen(
                state =
                    AuthUiState(
                        serverUrl = "https://mail.example.com",
                        username = "person@example.com",
                        clientCertificateAlias = "Work identity",
                    ),
                onAction = {},
            )
        }
    }
}
