package dev.kosslan.mail.lib.emailhtml

/** Escapes a plain-text body and turns HTTP(S) URLs into safe anchor elements. */
public fun plainTextToSafeHtml(text: String): String {
    val escaped = escapeHtml(text)
    return WEB_URL_REGEX.replace(escaped) { match ->
        val url = match.value
        """<a href="$url" rel="noopener noreferrer">$url</a>"""
    }
}

/** Returns whether [html] declares a native dark color-scheme media rule. */
public fun hasNativeDarkMode(html: String): Boolean = NATIVE_DARK_REGEX.containsMatchIn(html)

/** Extracts unique content IDs referenced by `cid:` URIs in encounter order. */
public fun extractCidRefs(html: String): List<String> {
    val references = linkedSetOf<String>()
    CID_REFERENCE_REGEX.findAll(html).forEach { match ->
        references += match.groupValues[1].removePrefix("<").removeSuffix(">")
    }
    return references.toList()
}

/** Sanitizes [innerHtml] and wraps it in the fixed email-renderer document. */
public fun wrapEmailHtml(
    innerHtml: String,
    options: EmailHtmlOptions = EmailHtmlOptions(),
): String {
    val clean = sanitizeEmailHtml(innerHtml)
    val processed = if (options.blockRemoteImages) blockRemoteImageSources(clean) else clean
    val emailHasNativeDark = hasNativeDarkMode(processed)
    val applyInversion = options.isDark && !emailHasNativeDark
    val colorScheme = if (options.isDark && emailHasNativeDark) "light dark" else "light"
    val darkStyles = if (applyInversion) DARK_INVERSION_STYLES else ""
    val imageSourcePolicy =
        if (options.blockRemoteImages) {
            "img-src data: cid:"
        } else {
            "img-src data: cid: https: http:"
        }
    val contentSecurityPolicy =
        listOf(
            "default-src 'none'",
            "script-src 'none'",
            "style-src 'unsafe-inline'",
            "font-src data:",
            imageSourcePolicy,
            "base-uri 'none'",
            "form-action 'none'",
            "frame-ancestors 'none'",
        ).joinToString("; ")
    return completeDocument(
        colorScheme = colorScheme,
        contentSecurityPolicy = contentSecurityPolicy,
        styles = BASE_EMAIL_STYLES + darkStyles,
        body = processed,
        fixedContentWidth = fixedContentWidth(processed),
    )
}

/**
 * Detects the fixed pixel width an email was authored at, if any.
 *
 * The renderer runs without JavaScript, so it cannot measure the laid-out page
 * and scale it the way the reference client does. Instead the viewport is set
 * to the widest declared width and the WebView's overview mode zooms that
 * viewport out to fit the screen.
 */
internal fun fixedContentWidth(html: String): Int? =
    (WIDTH_ATTRIBUTE_REGEX.findAll(html) + WIDTH_STYLE_REGEX.findAll(html))
        .mapNotNull { it.groupValues[1].toIntOrNull() }
        .filter { it in MIN_FIXED_CONTENT_WIDTH..MAX_FIXED_CONTENT_WIDTH }
        .maxOrNull()

/** Wraps already-escaped plain-text HTML in the fixed monospace document. */
public fun wrapPlainTextEmail(innerHtml: String, isDark: Boolean = true): String {
    val clean = sanitizeEmailHtml(innerHtml)
    val colors =
        if (isDark) {
            Triple("#09090b", "#fafafa", "#60a5fa")
        } else {
            Triple("#ffffff", "#1a1a1a", "#1a73e8")
        }
    val styles =
        PLAIN_TEXT_STYLES
            .replace(BACKGROUND_TOKEN, colors.first)
            .replace(FOREGROUND_TOKEN, colors.second)
            .replace(LINK_TOKEN, colors.third)
    val contentSecurityPolicy =
        listOf(
            "default-src 'none'",
            "script-src 'none'",
            "style-src 'unsafe-inline'",
            "font-src data:",
            "img-src data:",
            "base-uri 'none'",
            "form-action 'none'",
            "frame-ancestors 'none'",
        ).joinToString("; ")
    return completeDocument(
        colorScheme = if (isDark) "dark" else "light",
        contentSecurityPolicy = contentSecurityPolicy,
        styles = styles,
        body = clean,
    )
}

/** Returns whether [html] has richer structure than a single plain-text wrapper. */
public fun hasMeaningfulHtmlBody(html: String): Boolean {
    val blockCount = BLOCK_ELEMENT_REGEX.findAll(html).count()
    return html.isNotBlank() &&
        (MEANINGFUL_HTML_REGEX.containsMatchIn(html) || blockCount > SINGLE_BLOCK)
}

/** Returns whether [html] contains an image or CSS resource that requires the network. */
public fun hasRemoteContent(html: String): Boolean = REMOTE_IMAGE_REGEX.containsMatchIn(html) ||
    REMOTE_BACKGROUND_REGEX.containsMatchIn(html) ||
    REMOTE_STYLE_REGEX.containsMatchIn(html)

private fun blockRemoteImageSources(html: String): String {
    var output =
        html.replace(REMOTE_IMAGE_CAPTURE_REGEX) { match ->
            val prefix = match.groupValues[PREFIX_GROUP]
            val quote = match.groupValues[QUOTE_GROUP]
            val url = match.groupValues[VALUE_GROUP]
            """$prefix$quote$quote alt="[remote image blocked]" data-blocked-src=$quote$url$quote"""
        }
    output = output.replace(SRCSET_REGEX, """srcset="""")
    output = output.replace(REMOTE_BACKGROUND_CAPTURE_REGEX, """background="""")
    return output.replace(STYLE_ATTRIBUTE_REGEX) { match ->
        val prefix = match.groupValues[PREFIX_GROUP]
        val quote = match.groupValues[QUOTE_GROUP]
        val style = match.groupValues[VALUE_GROUP].replace(REMOTE_CSS_URL_REGEX, "url()")
        "$prefix$quote$style$quote"
    }
}

private fun completeDocument(
    colorScheme: String,
    contentSecurityPolicy: String,
    styles: String,
    body: String,
    fixedContentWidth: Int? = null,
): String {
    val viewport =
        fixedContentWidth
            ?.let { "width=${it + BODY_PADDING_ALLOWANCE}" }
            ?: "width=device-width, initial-scale=1"
    return """
    <!doctype html>
    <html style="color-scheme: $colorScheme;">
    <head>
    <meta charset="utf-8">
    <meta name="viewport" content="$viewport">
    <meta http-equiv="Content-Security-Policy" content="$contentSecurityPolicy">
    <style>$styles</style>
    </head>
    <body>$body</body>
    </html>
    """.trimIndent()
}

private val WEB_URL_REGEX = Regex("""(https?://[^\s<>"']+)""")
private val WIDTH_ATTRIBUTE_REGEX =
    Regex("""\bwidth\s*=\s*["']?(\d{3,4})["'\s>]""", RegexOption.IGNORE_CASE)
private val WIDTH_STYLE_REGEX =
    Regex("""(?<![-\w])(?:min-)?width\s*:\s*(\d{3,4})px""", RegexOption.IGNORE_CASE)
private const val MIN_FIXED_CONTENT_WIDTH: Int = 480
private const val MAX_FIXED_CONTENT_WIDTH: Int = 1400
private const val BODY_PADDING_ALLOWANCE: Int = 32
private val NATIVE_DARK_REGEX =
    Regex("""prefers-color-scheme\s*:\s*dark""", RegexOption.IGNORE_CASE)
private val CID_REFERENCE_REGEX = Regex("""\bcid:([^"'\s)>]+)""", RegexOption.IGNORE_CASE)
private val MEANINGFUL_HTML_REGEX =
    Regex(
        """<(?:table|img|style|b|strong|i|em|u|font|h[1-6]|ul|ol|blockquote|br)\b|""" +
            """<a\b[^>]*\bhref=|<(?:div|span|p)\b[^>]*\bstyle=""",
        RegexOption.IGNORE_CASE,
    )
private val BLOCK_ELEMENT_REGEX =
    Regex("""<(?:p|div|blockquote|li)\b""", RegexOption.IGNORE_CASE)
private val REMOTE_IMAGE_REGEX =
    Regex("""<img\b[^>]*\bsrc\s*=\s*["'](?:https?://|//)""", RegexOption.IGNORE_CASE)
private val REMOTE_BACKGROUND_REGEX =
    Regex("""\bbackground\s*=\s*["'](?:https?://|//)""", RegexOption.IGNORE_CASE)
private val REMOTE_STYLE_REGEX =
    Regex(
        """\bstyle\s*=\s*["'][^"']*url\(\s*['"]?(?:https?:|//)""",
        RegexOption.IGNORE_CASE,
    )
private val REMOTE_IMAGE_CAPTURE_REGEX =
    Regex(
        """(<img\b[^>]*\bsrc\s*=\s*)(["'])(https?://[^"']*|//[^"']*)\2""",
        RegexOption.IGNORE_CASE,
    )
private val SRCSET_REGEX =
    Regex("""\bsrcset\s*=\s*(["'])[^"']*\1""", RegexOption.IGNORE_CASE)
private val REMOTE_BACKGROUND_CAPTURE_REGEX =
    Regex(
        """\bbackground\s*=\s*(["'])(https?://[^"']*|//[^"']*)\1""",
        RegexOption.IGNORE_CASE,
    )
private val STYLE_ATTRIBUTE_REGEX =
    Regex("""(\bstyle\s*=\s*)(["'])([^"']*)\2""", RegexOption.IGNORE_CASE)
private val REMOTE_CSS_URL_REGEX =
    Regex(
        """url\(\s*(['"]?)(?:https?:|//)[^'")\s]+\1\s*\)""",
        RegexOption.IGNORE_CASE,
    )
private const val BACKGROUND_TOKEN: String = "{background}"
private const val FOREGROUND_TOKEN: String = "{foreground}"
private const val LINK_TOKEN: String = "{link}"
private const val SINGLE_BLOCK: Int = 1
private const val PREFIX_GROUP: Int = 1
private const val QUOTE_GROUP: Int = 2
private const val VALUE_GROUP: Int = 3
