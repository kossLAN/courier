package dev.kosslan.mail.feature.mail

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.mail.MailRepository
import dev.kosslan.mail.core.model.ComposeBodyFormat
import dev.kosslan.mail.core.model.ContactSuggestion
import dev.kosslan.mail.core.model.EmailAddress
import dev.kosslan.mail.core.model.MailDraft
import dev.kosslan.mail.core.model.MailIdentity
import dev.kosslan.mail.core.model.Mailbox
import kotlinx.coroutines.flow.first

internal fun MailDraft.toUiState(accountId: String, previous: ComposeUiState): ComposeUiState =
    previous.copy(
        accountId = accountId,
        draft = this,
        toText = to.joinToString { it.email },
        ccText = cc.joinToString { it.email },
        bccText = bcc.joinToString { it.email },
        isLoading = false,
        showCcBcc = cc.isNotEmpty() || bcc.isNotEmpty(),
        error = null,
    )

internal fun String.parseAddresses(): List<EmailAddress> = split(',', ';')
    .map(String::trim)
    .filter(String::isNotEmpty)
    .map { value ->
        val email = value.substringAfter('<', value).substringBefore('>').trim()
        val name = value.substringBefore('<').trim().takeIf {
            value.contains('<') &&
                it.isNotEmpty()
        }
        EmailAddress(name, email)
    }.distinctBy { it.email.lowercase() }

internal fun String.withSuggestion(suggestion: ContactSuggestion): String {
    val completed =
        suggestion.displayName
            .takeIf(String::isNotBlank)
            ?.let { "$it <${suggestion.email}>" }
            ?: suggestion.email
    val prefix = substringBeforeLast(',', missingDelimiterValue = "")
    return if (prefix.isBlank()) "$completed, " else "${prefix.trimEnd()}, $completed, "
}

internal fun MailDraft.withBodyFormat(format: ComposeBodyFormat): MailDraft = when (format) {
    ComposeBodyFormat.RICH_TEXT ->
        copy(
            bodyFormat = format,
            htmlBody = htmlBody ?: "<p>$textBody</p>",
        )

    ComposeBodyFormat.PLAIN_TEXT -> copy(bodyFormat = format, htmlBody = null)
}

/**
 * Picks the identity whose address is the account's own address, falling back to
 * the first cached identity. JMAP identities carry no default flag, so matching
 * the account email is the closest thing to the server's default.
 */
internal fun List<MailIdentity>.defaultIdentity(accountEmail: String?): MailIdentity? = accountEmail
    ?.let { email -> firstOrNull { it.email.equals(email, ignoreCase = true) } }
    ?: firstOrNull()

internal suspend fun MailRepository?.sentMailboxId(): String? {
    var mailboxes = this?.observeMailboxes()?.first().orEmpty()
    if (mailboxes.none { it.hasSentRole() }) {
        this?.refreshMailboxes()
        mailboxes = this?.observeMailboxes()?.first().orEmpty()
    }
    return mailboxes.firstOrNull { mailbox -> mailbox.hasSentRole() }?.id
}

// Server roles are matched case-insensitively everywhere else in the app.
private fun Mailbox.hasSentRole(): Boolean = role?.equals(SENT_ROLE, ignoreCase = true) == true

internal fun MailDraft.validationError(sentMailboxId: String?): ComposeError? = when {
    to.isEmpty() && cc.isEmpty() && bcc.isEmpty() -> ComposeError.RECIPIENT
    identityId == null -> ComposeError.IDENTITY
    sentMailboxId == null -> ComposeError.SENT_MAILBOX
    else -> null
}

internal fun AppResult<*>.composeFailureError(): ComposeError? =
    (this as? AppResult.Failure)?.error?.toComposeError()

private const val SENT_ROLE = "sent"
