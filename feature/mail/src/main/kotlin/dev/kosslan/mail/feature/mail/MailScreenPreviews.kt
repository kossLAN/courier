package dev.kosslan.mail.feature.mail

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import dev.kosslan.mail.core.ui.MailTheme

@Preview(name = "Inbox light", showBackground = true)
@Composable
private fun InboxLightPreview() {
    MailTheme(darkTheme = false) {
        MailScreen(previewInboxState(), {}, {})
    }
}

@Preview(name = "Inbox dark", showBackground = true)
@Composable
private fun InboxDarkPreview() {
    MailTheme(darkTheme = true) {
        MailScreen(previewInboxState(), {}, {})
    }
}

@Preview(name = "Offline inbox light", showBackground = true)
@Composable
private fun OfflineInboxLightPreview() {
    MailTheme(darkTheme = false) {
        MailScreen(previewOfflineInboxState(), {}, {})
    }
}

@Preview(name = "Offline inbox dark", showBackground = true)
@Composable
private fun OfflineInboxDarkPreview() {
    MailTheme(darkTheme = true) {
        MailScreen(previewOfflineInboxState(), {}, {})
    }
}

@Preview(name = "Thread light", showBackground = true)
@Composable
private fun ThreadLightPreview() {
    MailTheme(darkTheme = false) {
        MailScreen(previewThreadState(), {}, {})
    }
}

@Preview(name = "Thread dark", showBackground = true)
@Composable
private fun ThreadDarkPreview() {
    MailTheme(darkTheme = true) {
        MailScreen(previewThreadState(), {}, {})
    }
}
