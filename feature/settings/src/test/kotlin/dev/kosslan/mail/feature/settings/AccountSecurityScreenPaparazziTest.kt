package dev.kosslan.mail.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import dev.kosslan.mail.core.data.security.SecurityCredential
import dev.kosslan.mail.core.data.security.SecurityEncryption
import dev.kosslan.mail.core.ui.MailTheme
import org.junit.Rule
import org.junit.Test

class AccountSecurityScreenPaparazziTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)

    @Test
    fun `account security light`() {
        paparazzi.snapshot { SnapshotAccountSecurity(false) }
    }

    @Test
    fun `account security dark`() {
        paparazzi.snapshot { SnapshotAccountSecurity(true) }
    }
}

@Composable
private fun SnapshotAccountSecurity(darkTheme: Boolean) {
    CompositionLocalProvider(LocalInspectionMode provides true) {
        MailTheme(darkTheme = darkTheme) {
            AccountSecurityScreen(
                state = accountSecurityPreviewState(),
                snackbarHostState = androidx.compose.material3.SnackbarHostState(),
                onBack = {},
                onOpenAuthenticator = {},
                onAction = {},
            )
        }
    }
}

internal fun accountSecurityPreviewState(): AccountSecurityUiState = AccountSecurityUiState(
    username = "ada@example.com",
    isPasswordAuthentication = true,
    displayName = "Ada Lovelace",
    encryption = SecurityEncryption.AES_256,
    appPasswords =
        listOf(
            SecurityCredential(
                id = "phone",
                description = "Android phone",
                createdAt = "2026-07-01T12:00:00Z",
                expiresAt = null,
                allowedIps = emptyList(),
            ),
        ),
)
