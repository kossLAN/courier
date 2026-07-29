package dev.kosslan.mail.feature.mail

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import dev.kosslan.mail.core.model.MailboxDrawerWidth
import dev.kosslan.mail.core.ui.MailTheme

@Preview(name = "Mailbox drawer light", showBackground = true)
@Composable
private fun MailboxDrawerLightPreview() {
    MailTheme {
        PreviewMailboxDrawer(MailboxDrawerWidth.PARTIAL)
    }
}

@Preview(name = "Mailbox drawer dark", showBackground = true)
@Composable
private fun MailboxDrawerDarkPreview() {
    MailTheme(darkTheme = true) {
        PreviewMailboxDrawer(MailboxDrawerWidth.PARTIAL)
    }
}

@Preview(name = "Mailbox drawer full light", showBackground = true)
@Composable
private fun MailboxDrawerFullLightPreview() {
    MailTheme {
        PreviewMailboxDrawer(MailboxDrawerWidth.FULL)
    }
}

@Preview(name = "Mailbox drawer full dark", showBackground = true)
@Composable
private fun MailboxDrawerFullDarkPreview() {
    MailTheme(darkTheme = true) {
        PreviewMailboxDrawer(MailboxDrawerWidth.FULL)
    }
}

/**
 * The open drawer at [width]. This renders the sheet rather than the whole
 * [MailboxDrawer] because a preview cannot drive a [androidx.compose.material3.DrawerState] open.
 */
@Composable
internal fun PreviewMailboxDrawer(width: MailboxDrawerWidth) {
    val state = previewInboxState()
    val accounts = previewAccounts()
    MailboxDrawerContent(
        accounts = accounts,
        accountMailboxes = accounts.associate { it.id to state.mailboxes },
        onClose = {},
        onMailboxSelect = { _, _ -> },
        navigation = MailNavigationActions(),
        modifier = Modifier.fillMaxWidth(width.fraction).fillMaxHeight(),
    )
}
