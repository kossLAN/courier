package dev.kosslan.mail.feature.mail

import androidx.compose.runtime.Immutable

/** App-owned destinations exposed to the mail feature without cross-feature dependencies. */
@Immutable
public data class MailNavigationActions(
    val onAccountSelect: (String) -> Unit = {},
    val onOpenAccountMailbox: (accountId: String, mailboxId: String) -> Unit = { _, _ -> },
    val onOpenUnifiedInbox: () -> Unit = {},
    val onOpenCalendar: () -> Unit = {},
    val onOpenContacts: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
)
