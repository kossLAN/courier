package dev.kosslan.mail.lib.emailhtml

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Compose intent used to seed a new message editor. */
public enum class ComposeMode {
    /** New message without quoted content. */
    COMPOSE,

    /** Reply to the sender. */
    REPLY,

    /** Reply to the sender and all recipients. */
    REPLY_ALL,

    /** Forward the source message. */
    FORWARD,
}

/** Display name and address used in quote and forwarding headers. */
public data class ComposeAddress(public val email: String? = null, public val name: String? = null)

/** Source message fields used to build reply and forward content. */
public data class ReplyMetadata(
    public val from: ComposeAddress? = null,
    public val to: List<ComposeAddress> = emptyList(),
    public val cc: List<ComposeAddress> = emptyList(),
    public val subject: String? = null,
    public val body: String? = null,
    public val htmlBody: String? = null,
    public val receivedAt: Instant? = null,
)

/** Clock display choice for a localized quote header. */
public enum class QuoteTimeFormat {
    /** Twelve-hour clock with an AM/PM marker. */
    TWELVE_HOUR,

    /** Twenty-four-hour clock. */
    TWENTY_FOUR_HOUR,
}

/** Localization settings applied to reply and forwarding headers. */
public data class QuoteHeaderOptions(
    public val timeFormat: QuoteTimeFormat = QuoteTimeFormat.TWENTY_FOUR_HOUR,
    public val locale: Locale = Locale.US,
    public val zoneId: ZoneId = ZoneId.systemDefault(),
    public val unknownLabel: String = "Unknown",
)

/** HTML and unique content IDs produced after converting inline editor images. */
public data class InlineImageRewrite(public val html: String, public val usedCids: List<String>)

/**
 * Builds the editor seed for a new message, reply, reply-all, or forward.
 *
 * Quoted HTML passes through the mail sanitizer before insertion. Plain text
 * is escaped and converted to line breaks.
 */
public fun buildInitialHtml(
    mode: ComposeMode,
    reply: ReplyMetadata? = null,
    options: QuoteHeaderOptions = QuoteHeaderOptions(),
): String = if (reply == null || mode == ComposeMode.COMPOSE) {
    EMPTY_EDITOR_PARAGRAPH
} else {
    reply.buildQuotedHtml(mode, options)
}

private fun ReplyMetadata.buildQuotedHtml(mode: ComposeMode, options: QuoteHeaderOptions): String {
    val quotedBody =
        when {
            htmlBody != null -> sanitizeEmailHtml(htmlBody)
            body != null -> escapeHtml(body).replace("\n", "<br>")
            else -> ""
        }
    return when {
        quotedBody.isEmpty() -> EMPTY_EDITOR_PARAGRAPH
        mode == ComposeMode.FORWARD -> buildForwardHtml(this, quotedBody, options)
        else -> buildReplyHtml(this, quotedBody, options)
    }
}

/** Converts editor HTML into the RN-compatible plain-text fallback body. */
public fun htmlToPlainText(html: String): String {
    if (html.isEmpty()) {
        return ""
    }
    return html
        .replace(BREAK_REGEX, "\n")
        .replace(PARAGRAPH_CLOSE_REGEX, "\n\n")
        .replace(LINE_CLOSE_REGEX, "\n")
        .replace(LIST_ITEM_OPEN_REGEX, "• ")
        .replace(TAG_REGEX, "")
        .decodeComposeEntities()
        .replace(EXCESSIVE_NEWLINES_REGEX, "\n\n")
        .replace(TRAILING_LINE_SPACE_REGEX, "\n")
        .trim()
}

/**
 * Rewrites editor images carrying `data-cid` to sendable `cid:` sources.
 *
 * Existing data sources are removed and each referenced content ID is
 * returned once in encounter order.
 */
public fun rewriteInlineImages(html: String): InlineImageRewrite {
    if (html.isEmpty() || !html.contains("data-cid=", ignoreCase = true)) {
        return InlineImageRewrite(html, emptyList())
    }
    val usedCids = linkedSetOf<String>()
    val rewritten =
        INLINE_IMAGE_REGEX.replace(html) { match ->
            val cid =
                match.groups[DOUBLE_QUOTED_CID_GROUP]?.value
                    ?: match.groups[SINGLE_QUOTED_CID_GROUP]?.value
                    ?: return@replace match.value
            if (cid.isEmpty()) {
                return@replace match.value
            }
            usedCids += cid
            val attributes =
                (
                    match.groups[BEFORE_CID_GROUP]?.value.orEmpty() +
                        match.groups[AFTER_CID_GROUP]?.value.orEmpty()
                    )
                    .replace(IMAGE_SOURCE_REGEX, "")
                    .trim()
            val suffix = if (attributes.isEmpty()) "" else " $attributes"
            """<img src="cid:${escapeHtml(cid)}"$suffix>"""
        }
    return InlineImageRewrite(rewritten, usedCids.toList())
}

private fun buildReplyHtml(
    reply: ReplyMetadata,
    quotedBody: String,
    options: QuoteHeaderOptions,
): String {
    val date = formatQuoteDate(reply.receivedAt, options)
    val sender = senderName(reply.from, options.unknownLabel)
    val header =
        if (date.isEmpty()) {
            "${escapeHtml(sender)} wrote:"
        } else {
            "On ${escapeHtml(date)}, ${escapeHtml(sender)} wrote:"
        }
    return buildString {
        append(EMPTY_EDITOR_PARAGRAPH)
        append("<div>")
        append(header)
        append("<br></div>")
        append("""<blockquote style="$BLOCKQUOTE_STYLE">""")
        append(quotedBody)
        append("</blockquote>")
    }
}

private fun buildForwardHtml(
    reply: ReplyMetadata,
    quotedBody: String,
    options: QuoteHeaderOptions,
): String = buildString {
    append(EMPTY_EDITOR_PARAGRAPH)
    append("<div>---------- Forwarded message ----------<br>")
    append("From: ")
    append(escapeHtml(senderName(reply.from, options.unknownLabel)))
    append("<br>Date: ")
    append(escapeHtml(formatQuoteDate(reply.receivedAt, options)))
    append("<br>Subject: ")
    append(escapeHtml(reply.subject.orEmpty()))
    append("<br><br></div>")
    append(quotedBody)
}

private fun senderName(from: ComposeAddress?, unknownLabel: String): String =
    from?.name?.takeIf(String::isNotEmpty)
        ?: from?.email?.takeIf(String::isNotEmpty)
        ?: unknownLabel

private fun formatQuoteDate(instant: Instant?, options: QuoteHeaderOptions): String {
    if (instant == null) {
        return ""
    }
    val pattern =
        when (options.timeFormat) {
            QuoteTimeFormat.TWELVE_HOUR -> "EEE, MMM d, yyyy, hh:mm a"
            QuoteTimeFormat.TWENTY_FOUR_HOUR -> "EEE, MMM d, yyyy, HH:mm"
        }
    return DateTimeFormatter
        .ofPattern(pattern, options.locale)
        .format(instant.atZone(options.zoneId))
}

private fun String.decodeComposeEntities(): String = replace(NON_BREAKING_SPACE_REGEX, " ")
    .replace(AMPERSAND_REGEX, "&")
    .replace(LESS_THAN_REGEX, "<")
    .replace(GREATER_THAN_REGEX, ">")
    .replace(QUOTE_REGEX, "\"")
    .replace(APOSTROPHE_REGEX, "'")

private const val EMPTY_EDITOR_PARAGRAPH = "<p><br></p>"
private const val BLOCKQUOTE_STYLE =
    "margin:0 0 0 0.8ex;border-left:2px solid #ccc;padding-left:1ex"
private const val BEFORE_CID_GROUP = 1
private const val DOUBLE_QUOTED_CID_GROUP = 3
private const val SINGLE_QUOTED_CID_GROUP = 4
private const val AFTER_CID_GROUP = 5
private val BREAK_REGEX = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
private val PARAGRAPH_CLOSE_REGEX =
    Regex("""</(p|div|blockquote|pre)>""", RegexOption.IGNORE_CASE)
private val LINE_CLOSE_REGEX = Regex("""</(li|h[1-6]|tr)>""", RegexOption.IGNORE_CASE)
private val LIST_ITEM_OPEN_REGEX = Regex("""<li[^>]*>""", RegexOption.IGNORE_CASE)
private val TAG_REGEX = Regex("""<[^>]+>""")
private val EXCESSIVE_NEWLINES_REGEX = Regex("""\n{3,}""")
private val TRAILING_LINE_SPACE_REGEX = Regex("""[ \t]+\n""")
private val NON_BREAKING_SPACE_REGEX = Regex("&nbsp;", RegexOption.IGNORE_CASE)
private val AMPERSAND_REGEX = Regex("&amp;", RegexOption.IGNORE_CASE)
private val LESS_THAN_REGEX = Regex("&lt;", RegexOption.IGNORE_CASE)
private val GREATER_THAN_REGEX = Regex("&gt;", RegexOption.IGNORE_CASE)
private val QUOTE_REGEX = Regex("&quot;", RegexOption.IGNORE_CASE)
private val APOSTROPHE_REGEX = Regex("&#39;", RegexOption.IGNORE_CASE)
private val INLINE_IMAGE_REGEX =
    Regex(
        """<img\b([^>]*?)\sdata-cid=("([^"]*)"|'([^']*)')([^>]*)>""",
        RegexOption.IGNORE_CASE,
    )
private val IMAGE_SOURCE_REGEX =
    Regex("""\ssrc=("[^"]*"|'[^']*')""", RegexOption.IGNORE_CASE)
