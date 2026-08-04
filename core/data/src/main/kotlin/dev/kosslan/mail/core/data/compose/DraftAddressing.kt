package dev.kosslan.mail.core.data.compose

import dev.kosslan.mail.core.model.ComposeMode
import dev.kosslan.mail.core.model.EmailAddress
import dev.kosslan.mail.core.model.EmailBody
import dev.kosslan.mail.core.model.MailIdentity

internal data class DraftAddressing(
    val to: List<EmailAddress> = emptyList(),
    val cc: List<EmailAddress> = emptyList(),
    val bcc: List<EmailAddress> = emptyList(),
)

internal fun addressing(
    mode: ComposeMode,
    source: EmailBody?,
    identity: MailIdentity?,
): DraftAddressing = when {
    source == null || mode == ComposeMode.NEW || mode == ComposeMode.FORWARD ->
        DraftAddressing()

    mode == ComposeMode.DRAFT ->
        DraftAddressing(to = source.to, cc = source.cc, bcc = source.bcc)

    mode == ComposeMode.REPLY ->
        DraftAddressing(to = source.replyTargets(identity))

    else -> replyAllAddressing(source, identity)
}

private fun replyAllAddressing(source: EmailBody, identity: MailIdentity?): DraftAddressing {
    val ownAddress = identity?.email?.lowercase()
    val to =
        (source.replyTargets(identity) + source.to)
            .distinctAddresses()
            .filterNot { address -> address.email.lowercase() == ownAddress }
    val toAddresses = to.mapTo(mutableSetOf()) { it.email.lowercase() }
    val cc =
        source.cc
            .distinctAddresses()
            .filterNot { address ->
                address.email.lowercase() == ownAddress ||
                    address.email.lowercase() in toAddresses
            }
    return DraftAddressing(to, cc)
}

/**
 * An explicit Reply-To always wins. Otherwise a reply targets the sender —
 * unless the active identity sent the message itself, in which case it
 * re-targets the original recipients so following up on sent mail never
 * addresses its author.
 */
private fun EmailBody.replyTargets(identity: MailIdentity?): List<EmailAddress> {
    val explicit = replyTo.distinctAddresses()
    if (explicit.isNotEmpty()) return explicit
    val senders = from.distinctAddresses()
    val ownAddress = identity?.email?.lowercase()
    val sentBySelf =
        ownAddress != null &&
            senders.isNotEmpty() &&
            senders.all { it.email.lowercase() == ownAddress }
    return if (sentBySelf) to.distinctAddresses().ifEmpty { senders } else senders
}

private fun List<EmailAddress>.distinctAddresses(): List<EmailAddress> =
    distinctBy { address -> address.email.lowercase() }
