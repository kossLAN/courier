package dev.kosslan.mail.feature.mail

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import dev.kosslan.mail.core.model.MailboxDrawerWidth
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
    fun `mailbox drawer light`() {
        paparazzi.snapshot {
            SnapshotMailboxDrawer(MailboxDrawerWidth.PARTIAL, darkTheme = false)
        }
    }

    @Test
    fun `mailbox drawer dark`() {
        paparazzi.snapshot {
            SnapshotMailboxDrawer(MailboxDrawerWidth.PARTIAL, darkTheme = true)
        }
    }

    // The configurable width is the whole point of the drawer, so both settings
    // are pinned rather than just the default.
    @Test
    fun `mailbox drawer full width light`() {
        paparazzi.snapshot {
            SnapshotMailboxDrawer(MailboxDrawerWidth.FULL, darkTheme = false)
        }
    }

    @Test
    fun `mailbox drawer full width dark`() {
        paparazzi.snapshot {
            SnapshotMailboxDrawer(MailboxDrawerWidth.FULL, darkTheme = true)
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

    // The merged inbox renders the shared message list: its own title, and no
    // account attribution on any row.
    @Test
    fun `unified inbox light`() {
        paparazzi.snapshot {
            SnapshotMailScreen(previewUnifiedInboxState(), darkTheme = false)
        }
    }

    @Test
    fun `unified inbox dark`() {
        paparazzi.snapshot {
            SnapshotMailScreen(previewUnifiedInboxState(), darkTheme = true)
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
    fun `mailbox drawer light large font`() {
        paparazzi.snapshot {
            SnapshotMailboxDrawer(MailboxDrawerWidth.PARTIAL, darkTheme = false)
        }
    }

    @Test
    fun `mailbox drawer dark large font`() {
        paparazzi.snapshot {
            SnapshotMailboxDrawer(MailboxDrawerWidth.PARTIAL, darkTheme = true)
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
private fun SnapshotMailboxDrawer(width: MailboxDrawerWidth, darkTheme: Boolean) {
    CompositionLocalProvider(LocalInspectionMode provides true) {
        MailTheme(darkTheme = darkTheme) {
            PreviewMailboxDrawer(width)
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
