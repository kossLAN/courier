package dev.kosslan.mail.lib.emailhtml

/**
 * Removes the dangerous tags, attributes, comments, and URI schemes defined by
 * the RN email renderer's regex sanitizer.
 *
 * This is defense in depth. The Android [android.webkit.WebView] boundary also
 * disables JavaScript, file access, content access, and uncontrolled network
 * requests.
 */
public fun sanitizeEmailHtml(html: String): String {
    var output = stripHtmlComments(html)
    var previous: String
    do {
        previous = output
        FORBIDDEN_TAGS.forEach { tag ->
            output = output.replace(pairedTagRegex(tag), "")
            output = output.replace(singleTagRegex(tag), "")
            output = output.replace(closingTagRegex(tag), "")
        }
    } while (output != previous)
    output = stripDangerousAttributes(output)
    return sanitizeUris(output)
}

/** Escapes text for insertion into an HTML text node. */
public fun escapeHtml(value: String): String = HTML_ESCAPE_REGEX.replace(value) { match ->
    HTML_ESCAPES.getValue(match.value)
}

private fun stripHtmlComments(html: String): String = html.replace(HTML_COMMENT_REGEX, "")

private fun pairedTagRegex(tag: String): Regex = Regex(
    """<$tag\b[^>]*>[\s\S]*?</$tag\s*>""",
    RegexOption.IGNORE_CASE,
)

private fun singleTagRegex(tag: String): Regex = Regex(
    """<$tag\b[^>]*?/?>""",
    RegexOption.IGNORE_CASE,
)

private fun closingTagRegex(tag: String): Regex = Regex(
    """</$tag\s*>""",
    RegexOption.IGNORE_CASE,
)

private fun stripDangerousAttributes(html: String): String =
    DANGEROUS_ATTRIBUTE_REGEXES.fold(html) { current, regex ->
        current.replace(regex, "")
    }

private fun sanitizeUris(html: String): String =
    URI_ATTRIBUTE_REGEXES.fold(html) { current, regex ->
        current.replace(regex) { match ->
            val prefix = match.groupValues[PREFIX_GROUP]
            val openQuote = match.groupValues[OPEN_QUOTE_GROUP]
            val value = match.groupValues[VALUE_GROUP]
            val closeQuote = match.groupValues[CLOSE_QUOTE_GROUP]
            "$prefix$openQuote${safeUri(value)}$closeQuote"
        }
    }

private fun safeUri(raw: String): String {
    val decoded =
        raw
            .replace(HEX_ENTITY_REGEX) { match ->
                decodeCodePoint(match.groupValues[1], HEX_RADIX)
            }
            .replace(DECIMAL_ENTITY_REGEX) { match ->
                decodeCodePoint(match.groupValues[1], DECIMAL_RADIX)
            }
            .replace(NAMED_URI_ENTITY_REGEX) { match ->
                when (match.groupValues[1].lowercase()) {
                    "amp" -> "&"
                    "colon" -> ":"
                    else -> ""
                }
            }
            .replace(CONTROL_CHARACTER_REGEX, "")
    val normalized = decoded.trim().lowercase()
    val scheme = URI_SCHEME_REGEX.find(normalized)?.groupValues?.get(1)
    return when {
        scheme == null -> raw
        scheme in ALLOWED_URI_SCHEMES -> raw
        scheme == DATA_SCHEME && ALLOWED_DATA_IMAGE_REGEX.containsMatchIn(normalized) -> raw
        else -> BLOCKED_URI
    }
}

private fun decodeCodePoint(value: String, radix: Int): String {
    val codePoint =
        value.toIntOrNull(radix)?.takeIf {
            it in Character.MIN_CODE_POINT..Character.MAX_CODE_POINT
        } ?: return ""
    return String(Character.toChars(codePoint))
}

private val FORBIDDEN_TAGS =
    listOf(
        "script",
        "iframe",
        "object",
        "embed",
        "form",
        "input",
        "button",
        "textarea",
        "select",
        "option",
        "meta",
        "link",
        "base",
        "style",
        "svg",
        "math",
        "frame",
        "frameset",
        "applet",
        "portal",
        "noscript",
        "noembed",
        "noframes",
        "xmp",
        "plaintext",
        "listing",
        "template",
        "slot",
        "shadow",
    )
private val HTML_ESCAPES =
    mapOf(
        "&" to "&amp;",
        "<" to "&lt;",
        ">" to "&gt;",
        "\"" to "&quot;",
        "'" to "&#39;",
    )
private val HTML_COMMENT_REGEX = Regex("""<!--[\s\S]*?-->""")
private val HTML_ESCAPE_REGEX = Regex("""[&<>"']""")
private const val DANGEROUS_ATTRIBUTES: String =
    """(?:on[a-z]+|srcdoc|srcset|ping|formmethod|formenctype|formtarget|form)"""
private val DANGEROUS_ATTRIBUTE_REGEXES =
    listOf(
        Regex("""\s+$DANGEROUS_ATTRIBUTES\s*=\s*"[^"]*"""", RegexOption.IGNORE_CASE),
        Regex("""\s+$DANGEROUS_ATTRIBUTES\s*=\s*'[^']*'""", RegexOption.IGNORE_CASE),
        Regex("""\s+$DANGEROUS_ATTRIBUTES\s*=\s*[^\s>]+""", RegexOption.IGNORE_CASE),
    )
private const val URI_ATTRIBUTES: String =
    """(?:href|src|action|xlink:href|formaction|poster|background)"""
private val URI_ATTRIBUTE_REGEXES =
    listOf(
        Regex(
            """(\b$URI_ATTRIBUTES\s*=\s*)(")([^"]*)(")""",
            RegexOption.IGNORE_CASE,
        ),
        Regex(
            """(\b$URI_ATTRIBUTES\s*=\s*)(')([^']*)(')""",
            RegexOption.IGNORE_CASE,
        ),
        Regex(
            """(\b$URI_ATTRIBUTES\s*=\s*)()([^\s>"']+)()""",
            RegexOption.IGNORE_CASE,
        ),
    )
private val HEX_ENTITY_REGEX = Regex("""&#x([0-9a-f]+);?""", RegexOption.IGNORE_CASE)
private val DECIMAL_ENTITY_REGEX = Regex("""&#(\d+);?""")
private val NAMED_URI_ENTITY_REGEX =
    Regex("""&(amp|colon|tab|newline);?""", RegexOption.IGNORE_CASE)
private val CONTROL_CHARACTER_REGEX = Regex("""[\u0000-\u001f\u007f]""")
private val URI_SCHEME_REGEX = Regex("""^([a-z][a-z0-9+.-]*):""")
private val ALLOWED_DATA_IMAGE_REGEX =
    Regex(
        """^data:image/(?:png|gif|jpe?g|webp|avif|bmp|x-icon|vnd\.microsoft\.icon)(?:[;,])""",
    )
private val ALLOWED_URI_SCHEMES = setOf("http", "https", "mailto", "tel", "sms", "cid")
private const val HEX_RADIX: Int = 16
private const val DECIMAL_RADIX: Int = 10
private const val DATA_SCHEME: String = "data"
private const val BLOCKED_URI: String = "#blocked"
private const val PREFIX_GROUP: Int = 1
private const val OPEN_QUOTE_GROUP: Int = 2
private const val VALUE_GROUP: Int = 3
private const val CLOSE_QUOTE_GROUP: Int = 4
