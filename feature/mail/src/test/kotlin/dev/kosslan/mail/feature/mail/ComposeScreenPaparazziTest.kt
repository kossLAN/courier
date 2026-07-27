package dev.kosslan.mail.feature.mail

import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import dev.kosslan.mail.core.model.ComposeBodyFormat
import dev.kosslan.mail.core.ui.MailTheme
import org.junit.Rule
import org.junit.Test

class ComposeScreenPaparazziTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)

    @Test
    fun `compose light`() {
        paparazzi.snapshot {
            SnapshotComposeScreen(darkTheme = false)
        }
    }

    @Test
    fun `compose dark`() {
        paparazzi.snapshot {
            SnapshotComposeScreen(darkTheme = true)
        }
    }

    @Test
    fun `compose loading light`() {
        paparazzi.snapshot {
            SnapshotLoadingComposeScreen(darkTheme = false)
        }
    }

    @Test
    fun `compose loading dark`() {
        paparazzi.snapshot {
            SnapshotLoadingComposeScreen(darkTheme = true)
        }
    }

    @Test
    fun `compose keeps details when body is scrolled`() {
        paparazzi.snapshot {
            SnapshotScrolledComposeScreen()
        }
    }

    @Test
    fun `scheduled light`() {
        paparazzi.snapshot {
            SnapshotScheduledScreen(darkTheme = false)
        }
    }

    @Test
    fun `scheduled dark`() {
        paparazzi.snapshot {
            SnapshotScheduledScreen(darkTheme = true)
        }
    }
}

class ComposeScreenLargeFontPaparazziTest {
    @get:Rule
    val paparazzi =
        Paparazzi(
            deviceConfig = DeviceConfig.PIXEL_5.copy(fontScale = 1.5f),
        )

    @Test
    fun `compose light large font`() {
        paparazzi.snapshot {
            SnapshotComposeScreen(darkTheme = false)
        }
    }

    @Test
    fun `compose dark large font`() {
        paparazzi.snapshot {
            SnapshotComposeScreen(darkTheme = true)
        }
    }

    @Test
    fun `scheduled light large font`() {
        paparazzi.snapshot {
            SnapshotScheduledScreen(darkTheme = false)
        }
    }

    @Test
    fun `scheduled dark large font`() {
        paparazzi.snapshot {
            SnapshotScheduledScreen(darkTheme = true)
        }
    }
}

@Composable
private fun SnapshotComposeScreen(darkTheme: Boolean, bodyScrollPosition: Int = 0) {
    CompositionLocalProvider(LocalInspectionMode provides true) {
        MailTheme(darkTheme = darkTheme) {
            ComposeScreen(
                state = previewComposeState(),
                onAction = {},
                onBack = {},
                bodyScrollState = rememberScrollState(bodyScrollPosition),
            )
        }
    }
}

@Composable
private fun SnapshotLoadingComposeScreen(darkTheme: Boolean) {
    MailTheme(darkTheme = darkTheme) {
        ComposeScreen(ComposeUiState(), {}, {})
    }
}

@Composable
private fun SnapshotScrolledComposeScreen() {
    val state = previewComposeState()
    val draft = checkNotNull(state.draft)
    val longBody = (1..SCROLLED_BODY_LINE_COUNT).joinToString("\n") { "Body line $it" }
    CompositionLocalProvider(LocalInspectionMode provides true) {
        MailTheme(darkTheme = false) {
            ComposeScreen(
                state =
                    state.copy(
                        draft =
                            draft.copy(
                                bodyFormat = ComposeBodyFormat.PLAIN_TEXT,
                                htmlBody = null,
                                textBody = longBody,
                            ),
                    ),
                onAction = {},
                onBack = {},
                bodyScrollState = rememberScrollState(240),
            )
        }
    }
}

@Composable
private fun SnapshotScheduledScreen(darkTheme: Boolean) {
    MailTheme(darkTheme = darkTheme) {
        ScheduledScreen(previewScheduledState(), {}, {})
    }
}

private const val SCROLLED_BODY_LINE_COUNT = 50
