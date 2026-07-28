package dev.kosslan.mail.core.data.compose

import dev.kosslan.mail.core.model.ComposeBodyFormat
import dev.kosslan.mail.core.model.ComposeMode
import dev.kosslan.mail.core.model.DraftAttachment
import dev.kosslan.mail.core.model.EmailAddress
import dev.kosslan.mail.core.model.EmailAttachment
import dev.kosslan.mail.core.model.EmailBody
import dev.kosslan.mail.core.model.MailDraft
import dev.kosslan.mail.core.model.MailIdentity
import dev.kosslan.mail.lib.emailhtml.ComposeAddress
import dev.kosslan.mail.lib.emailhtml.QuoteHeaderOptions
import dev.kosslan.mail.lib.emailhtml.QuoteTimeFormat
import dev.kosslan.mail.lib.emailhtml.ReplyMetadata
import dev.kosslan.mail.lib.emailhtml.buildInitialHtml
import dev.kosslan.mail.lib.emailhtml.htmlToPlainText
import dev.kosslan.mail.lib.emailhtml.plainTextToSafeHtml
import java.time.Instant
import java.util.Locale

/** Localization choices used while generating quoted compose content. */
public data class ComposeDraftOptions(
    public val locale: Locale = Locale.getDefault(),
    public val use24HourTime: Boolean = true,
    public val unknownSenderLabel: String = "Unknown",
)

/** Builds new, reply, reply-all, and forward drafts from cached domain data. */
public object ComposeDraftFactory {
    /** Creates a complete initial autosave snapshot for [mode]. */
    public fun create(
        id: String,
        mode: ComposeMode,
        source: EmailBody?,
        identity: MailIdentity?,
        now: Instant,
        options: ComposeDraftOptions = ComposeDraftOptions(),
    ): MailDraft {
        if (mode == ComposeMode.DRAFT && source != null) {
            return continueDraft(id, source, identity, now)
        }
        val addressing = addressing(mode, source, identity)
        val seed =
            buildInitialHtml(
                mode = mode.toLibraryMode(),
                reply = source?.toReplyMetadata(),
                options =
                    QuoteHeaderOptions(
                        timeFormat =
                            if (options.use24HourTime) {
                                QuoteTimeFormat.TWENTY_FOUR_HOUR
                            } else {
                                QuoteTimeFormat.TWELVE_HOUR
                            },
                        locale = options.locale,
                        unknownLabel = options.unknownSenderLabel,
                    ),
            ).withSignature(identity)
        return MailDraft(
            id = id,
            mode = mode,
            bodyFormat = ComposeBodyFormat.RICH_TEXT,
            identityId = identity?.id,
            from = identity?.let { EmailAddress(it.name, it.email) },
            to = addressing.to,
            cc = addressing.cc,
            subject = subject(mode, source?.summary?.subject),
            htmlBody = seed,
            textBody = htmlToPlainText(seed),
            attachments =
                if (mode == ComposeMode.FORWARD) {
                    source?.attachments.orEmpty().mapIndexed(::forwardAttachment)
                } else {
                    emptyList()
                },
            inReplyTo =
                source
                    ?.messageId
                    ?.takeIf { mode == ComposeMode.REPLY || mode == ComposeMode.REPLY_ALL },
            references =
                source
                    ?.replyReferences()
                    ?.takeIf { mode == ComposeMode.REPLY || mode == ComposeMode.REPLY_ALL },
            createdAt = now,
            updatedAt = now,
        )
    }

    /** Rebuilds the editor snapshot of a saved draft email verbatim. */
    private fun continueDraft(
        id: String,
        source: EmailBody,
        identity: MailIdentity?,
        now: Instant,
    ): MailDraft {
        val addressing = addressing(ComposeMode.DRAFT, source, identity)
        val html = source.sanitizedHtml ?: plainTextToSafeHtml(source.plainText.orEmpty())
        return MailDraft(
            id = id,
            mode = ComposeMode.DRAFT,
            bodyFormat = ComposeBodyFormat.RICH_TEXT,
            identityId = identity?.id,
            from = source.from.firstOrNull() ?: identity?.let { EmailAddress(it.name, it.email) },
            to = addressing.to,
            cc = addressing.cc,
            bcc = addressing.bcc,
            subject = source.summary.subject.orEmpty(),
            htmlBody = html,
            textBody = htmlToPlainText(html),
            attachments = source.attachments.mapIndexed(::forwardAttachment),
            references = source.references,
            sourceEmailId = source.summary.id,
            createdAt = now,
            updatedAt = now,
        )
    }
}

/** Replaces rich editor HTML and its plain fallback at [updatedAt]. */
public fun MailDraft.withRichTextHtml(html: String, updatedAt: Instant): MailDraft = copy(
    bodyFormat = ComposeBodyFormat.RICH_TEXT,
    htmlBody = html,
    textBody = htmlToPlainText(html),
    updatedAt = updatedAt,
)

private fun subject(mode: ComposeMode, value: String?): String {
    val subject = value.orEmpty()
    return when (mode) {
        ComposeMode.NEW -> subject

        ComposeMode.REPLY, ComposeMode.REPLY_ALL ->
            if (subject.startsWith("re:", ignoreCase = true)) subject else "Re: $subject"

        ComposeMode.FORWARD ->
            if (subject.startsWith("fwd:", ignoreCase = true)) subject else "Fwd: $subject"

        ComposeMode.DRAFT -> subject
    }
}

private fun ComposeMode.toLibraryMode(): dev.kosslan.mail.lib.emailhtml.ComposeMode = when (this) {
    ComposeMode.NEW, ComposeMode.DRAFT -> dev.kosslan.mail.lib.emailhtml.ComposeMode.COMPOSE
    ComposeMode.REPLY -> dev.kosslan.mail.lib.emailhtml.ComposeMode.REPLY
    ComposeMode.REPLY_ALL -> dev.kosslan.mail.lib.emailhtml.ComposeMode.REPLY_ALL
    ComposeMode.FORWARD -> dev.kosslan.mail.lib.emailhtml.ComposeMode.FORWARD
}

private fun EmailBody.toReplyMetadata(): ReplyMetadata = ReplyMetadata(
    from = from.firstOrNull()?.toComposeAddress(),
    to = to.map(EmailAddress::toComposeAddress),
    cc = cc.map(EmailAddress::toComposeAddress),
    subject = summary.subject,
    body = plainText,
    htmlBody = sanitizedHtml,
    receivedAt = sentAt ?: summary.receivedAt,
)

private fun EmailAddress.toComposeAddress(): ComposeAddress = ComposeAddress(email, name)

private fun String.withSignature(identity: MailIdentity?): String {
    val signature =
        identity?.htmlSignature
            ?: identity?.textSignature?.let(::plainTextToSafeHtml)
            ?: return this
    return replaceFirst(
        EMPTY_PARAGRAPH,
        "$EMPTY_PARAGRAPH<div class=\"signature\">$signature</div>",
    )
}

private fun forwardAttachment(index: Int, attachment: EmailAttachment): DraftAttachment =
    DraftAttachment(
        id = "forward-$index-${attachment.blobId}",
        contentUri = null,
        blobId = attachment.blobId,
        type = attachment.type,
        name = attachment.name ?: "attachment",
        size = attachment.size,
        disposition = attachment.disposition ?: "attachment",
        contentId = attachment.contentId,
    )

private fun EmailBody.replyReferences(): String? {
    val message = messageId ?: return references
    val existing = references
    return when {
        existing.isNullOrBlank() -> message
        existing.contains(message) -> existing
        else -> "$existing $message"
    }
}

private const val EMPTY_PARAGRAPH = "<p><br></p>"
