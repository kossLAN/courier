package dev.kosslan.mail.feature.mail

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import dev.kosslan.mail.core.ui.MailTheme
import org.junit.Rule
import org.junit.Test

class MailScreenPaparazziTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)

    @Test
    fun `inbox light`() {
        paparazzi.snapshot {
            SnapshotMailScreen(previewInboxState(), darkTheme = false)
        }
    }

    @Test
    fun `inbox dark`() {
        paparazzi.snapshot {
            SnapshotMailScreen(previewInboxState(), darkTheme = true)
        }
    }

    @Test
    fun `offline inbox light`() {
        paparazzi.snapshot {
            SnapshotMailScreen(previewOfflineInboxState(), darkTheme = false)
        }
    }

    @Test
    fun `offline inbox dark`() {
        paparazzi.snapshot {
            SnapshotMailScreen(previewOfflineInboxState(), darkTheme = true)
        }
    }

    @Test
    fun `thread light`() {
        paparazzi.snapshot {
            SnapshotMailScreen(previewThreadState(), darkTheme = false)
        }
    }

    @Test
    fun `thread dark`() {
        paparazzi.snapshot {
            SnapshotMailScreen(previewThreadState(), darkTheme = true)
        }
    }

    @Test
    fun `mailboxes page light`() {
        paparazzi.snapshot {
            SnapshotMailboxNavigation(darkTheme = false)
        }
    }

    @Test
    fun `mailboxes page dark`() {
        paparazzi.snapshot {
            SnapshotMailboxNavigation(darkTheme = true)
        }
    }

    @Test
    fun `reply actions light`() {
        paparazzi.snapshot {
            SnapshotReplyActions(darkTheme = false)
        }
    }

    @Test
    fun `reply actions dark`() {
        paparazzi.snapshot {
            SnapshotReplyActions(darkTheme = true)
        }
    }
}

class MailScreenLargeFontPaparazziTest {
    @get:Rule
    val paparazzi =
        Paparazzi(
            deviceConfig = DeviceConfig.PIXEL_5.copy(fontScale = 1.5f),
        )

    @Test
    fun `inbox light large font`() {
        paparazzi.snapshot {
            SnapshotMailScreen(previewInboxState(), darkTheme = false)
        }
    }

    @Test
    fun `inbox dark large font`() {
        paparazzi.snapshot {
            SnapshotMailScreen(previewInboxState(), darkTheme = true)
        }
    }

    @Test
    fun `offline inbox light large font`() {
        paparazzi.snapshot {
            SnapshotMailScreen(previewOfflineInboxState(), darkTheme = false)
        }
    }

    @Test
    fun `offline inbox dark large font`() {
        paparazzi.snapshot {
            SnapshotMailScreen(previewOfflineInboxState(), darkTheme = true)
        }
    }

    @Test
    fun `thread light large font`() {
        paparazzi.snapshot {
            SnapshotMailScreen(previewThreadState(), darkTheme = false)
        }
    }

    @Test
    fun `thread dark large font`() {
        paparazzi.snapshot {
            SnapshotMailScreen(previewThreadState(), darkTheme = true)
        }
    }

    @Test
    fun `mailboxes page light large font`() {
        paparazzi.snapshot {
            SnapshotMailboxNavigation(darkTheme = false)
        }
    }

    @Test
    fun `mailboxes page dark large font`() {
        paparazzi.snapshot {
            SnapshotMailboxNavigation(darkTheme = true)
        }
    }
}

class UnifiedInboxScreenPaparazziTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)

    @Test
    fun `unified inbox light`() {
        paparazzi.snapshot {
            SnapshotUnifiedInbox(darkTheme = false)
        }
    }

    @Test
    fun `unified inbox dark`() {
        paparazzi.snapshot {
            SnapshotUnifiedInbox(darkTheme = true)
        }
    }
}

class UnifiedInboxScreenLargeFontPaparazziTest {
    @get:Rule
    val paparazzi =
        Paparazzi(
            deviceConfig = DeviceConfig.PIXEL_5.copy(fontScale = 1.5f),
        )

    @Test
    fun `unified inbox light large font`() {
        paparazzi.snapshot {
            SnapshotUnifiedInbox(darkTheme = false)
        }
    }

    @Test
    fun `unified inbox dark large font`() {
        paparazzi.snapshot {
            SnapshotUnifiedInbox(darkTheme = true)
        }
    }
}

@Composable
private fun SnapshotMailScreen(state: MailUiState, darkTheme: Boolean) {
    CompositionLocalProvider(LocalInspectionMode provides true) {
        MailTheme(darkTheme = darkTheme) {
            MailScreen(state, {}, {})
        }
    }
}

@Composable
private fun SnapshotUnifiedInbox(darkTheme: Boolean) {
    CompositionLocalProvider(LocalInspectionMode provides true) {
        MailTheme(darkTheme = darkTheme) {
            UnifiedInboxScreen(previewUnifiedInboxState(), {}, {}, {}, {}, {}, {}, {})
        }
    }
}

@Composable
private fun SnapshotMailboxNavigation(darkTheme: Boolean) {
    CompositionLocalProvider(LocalInspectionMode provides true) {
        MailTheme(darkTheme = darkTheme) {
            PreviewMailboxNavigation()
        }
    }
}

@Composable
private fun SnapshotReplyActions(darkTheme: Boolean) {
    CompositionLocalProvider(LocalInspectionMode provides true) {
        MailTheme(darkTheme = darkTheme) {
            val body = checkNotNull(previewThreadState().thread).bodies.first()
            Surface(modifier = Modifier.fillMaxSize()) {
                ThreadActionSheetContent(body, { _, _ -> }, {}, {}, {}, {}, {})
            }
        }
    }
}
