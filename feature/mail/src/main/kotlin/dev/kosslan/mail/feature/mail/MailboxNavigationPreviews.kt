package dev.kosslan.mail.feature.mail

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import dev.kosslan.mail.core.ui.MailTheme

@Preview(name = "Mailboxes light", showBackground = true)
@Composable
private fun MailboxNavigationLightPreview() {
    MailTheme {
        PreviewMailboxNavigation()
    }
}

@Preview(name = "Mailboxes dark", showBackground = true)
@Composable
private fun MailboxNavigationDarkPreview() {
    MailTheme(darkTheme = true) {
        PreviewMailboxNavigation()
    }
}

@Composable
internal fun PreviewMailboxNavigation() {
    val state = previewInboxState()
    val accounts = previewAccounts()
    MailboxNavigationScreen(
        state = state,
        accounts = accounts,
        accountMailboxes = accounts.associate { it.id to state.mailboxes },
        activeAccountId = state.accountId,
        unifiedSelected = false,
        onBack = {},
        onMailboxSelect = {},
        onAccountMailboxSelect = { _, _ -> },
        navigation = MailNavigationActions(),
    )
}
