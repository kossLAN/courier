package dev.kosslan.mail.core.data.mail

import dev.kosslan.mail.core.database.StoredEmailBody
import dev.kosslan.mail.core.jmap.EmailAddressDto
import dev.kosslan.mail.core.jmap.EmailAttachmentDto
import dev.kosslan.mail.core.jmap.EmailBodyPartDto
import dev.kosslan.mail.core.jmap.EmailDto
import dev.kosslan.mail.core.jmap.JmapJson
import dev.kosslan.mail.core.model.EmailAddress
import dev.kosslan.mail.core.model.EmailAttachment
import dev.kosslan.mail.core.model.EmailBody
import dev.kosslan.mail.lib.emailhtml.sanitizeEmailHtml
import java.time.Instant
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal fun EmailDto.toStoredBody(
    cachedAtEpochMillis: Long,
    json: Json = JmapJson.default,
): StoredEmailBody {
    val html = bodyText(htmlBody)
    return StoredEmailBody(
        emailId = id,
        payloadJson = json.encodeToString(this),
        sanitizedHtml = html?.let(::sanitizeEmailHtml),
        plainText = bodyText(textBody),
        cachedAtEpochMillis = cachedAtEpochMillis,
        lastAccessedAtEpochMillis = cachedAtEpochMillis,
    )
}

internal fun StoredEmailBody.toDomain(
    localAccountId: String,
    json: Json = JmapJson.default,
): EmailBody {
    val email = json.decodeFromString<EmailDto>(payloadJson)
    return EmailBody(
        summary = email.toStored().toDomain(localAccountId),
        sentAt = email.sentAt?.let(Instant::parse),
        from = email.from.orEmpty().map(EmailAddressDto::toDomain),
        to = email.to.orEmpty().map(EmailAddressDto::toDomain),
        cc = email.cc.orEmpty().map(EmailAddressDto::toDomain),
        bcc = email.bcc.orEmpty().map(EmailAddressDto::toDomain),
        replyTo = email.replyTo.orEmpty().map(EmailAddressDto::toDomain),
        sanitizedHtml = sanitizedHtml,
        plainText = plainText,
        attachments = email.attachments.map { it.toDomain(localAccountId) },
        rawBlobId = email.blobId,
        messageId = email.messageId.toHeaderText(),
        references = email.references.toHeaderText(),
    )
}

/**
 * Rebuilds an RFC 5322 header value from the parsed form. RFC 8621 strips the
 * angle brackets, but In-Reply-To and References must carry them, so they go
 * back on — tolerating a server that never removed them.
 */
private fun List<String>?.toHeaderText(): String? = this
    ?.filter(String::isNotBlank)
    ?.takeIf(List<String>::isNotEmpty)
    ?.joinToString(separator = " ") { id ->
        if (id.startsWith("<")) id else "<$id>"
    }

private fun EmailDto.bodyText(parts: List<EmailBodyPartDto>): String? = parts
    .mapNotNull { part -> part.partId?.let(bodyValues::get)?.value }
    .takeIf(List<String>::isNotEmpty)
    ?.joinToString(separator = "\n")

private fun EmailAddressDto.toDomain(): EmailAddress = EmailAddress(name, email)

private fun EmailAttachmentDto.toDomain(localAccountId: String): EmailAttachment = EmailAttachment(
    localAccountId = localAccountId,
    blobId = blobId,
    type = type,
    name = name,
    size = size,
    disposition = disposition,
    contentId = cid,
)
