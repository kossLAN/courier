package dev.kosslan.mail.feature.mail

import dev.kosslan.mail.core.data.mail.MailRepository
import dev.kosslan.mail.core.model.Mailbox
import kotlinx.coroutines.flow.first

internal suspend fun MailRepository?.sentMailboxId(): String? = mailboxIdWithRole(SENT_ROLE)

internal suspend fun MailRepository?.draftsMailboxId(): String? = mailboxIdWithRole(DRAFTS_ROLE)

private suspend fun MailRepository?.mailboxIdWithRole(role: String): String? {
    var mailboxes = this?.observeMailboxes()?.first().orEmpty()
    if (mailboxes.none { it.hasRole(role) }) {
        this?.refreshMailboxes()
        mailboxes = this?.observeMailboxes()?.first().orEmpty()
    }
    return mailboxes.firstOrNull { mailbox -> mailbox.hasRole(role) }?.id
}

// Server roles are matched case-insensitively everywhere else in the app.
private fun Mailbox.hasRole(role: String): Boolean =
    this.role?.equals(role, ignoreCase = true) == true

private const val SENT_ROLE = "sent"
private const val DRAFTS_ROLE = "drafts"
