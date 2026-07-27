package dev.kosslan.mail.feature.auth

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import dev.kosslan.mail.core.ui.MailTheme

@Preview(name = "Auth light", showBackground = true, heightDp = 1040)
@Composable
private fun AuthScreenLightPreview() {
    MailTheme(darkTheme = false) {
        AuthScreen(
            state = previewState(),
            onAction = {},
        )
    }
}

@Preview(
    name = "Auth dark",
    showBackground = true,
    heightDp = 1040,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun AuthScreenDarkPreview() {
    MailTheme(darkTheme = true) {
        AuthScreen(
            state = previewState(),
            onAction = {},
        )
    }
}

private fun previewState(): AuthUiState = AuthUiState(
    serverUrl = "https://mail.example.com",
    username = "person@example.com",
    clientCertificateAlias = "Work identity",
)
