package dev.kosslan.mail.core.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.kosslan.mail.lib.emailhtml.EmailHtmlOptions
import dev.kosslan.mail.lib.emailhtml.plainTextToSafeHtml
import dev.kosslan.mail.lib.emailhtml.wrapEmailHtml
import dev.kosslan.mail.lib.emailhtml.wrapPlainTextEmail

/**
 * Renders sanitized email content in a locked-down, vertically scrolling WebView.
 *
 * The renderer sanitizes again at this final boundary, disables script and
 * local-file capabilities, and enforces remote-content policy in request
 * interception. Link navigation is always delegated to [onLinkClick].
 */
@Composable
public fun EmailWebView(
    html: String?,
    plainText: String?,
    modifier: Modifier = Modifier,
    isDark: Boolean = true,
    allowRemoteContent: Boolean = false,
    inlineResources: Map<String, EmailInlineResource> = emptyMap(),
    onLinkClick: (String) -> Unit = {},
) {
    if (LocalInspectionMode.current) {
        EmailContentPreview(
            content = plainText ?: html.orEmpty().previewText(),
            modifier = modifier,
        )
        return
    }
    val htmlOptions = EmailHtmlOptions(blockRemoteImages = !allowRemoteContent, isDark = isDark)
    val document =
        html?.let { wrapEmailHtml(innerHtml = it, options = htmlOptions) }
            ?: wrapPlainTextEmail(
                innerHtml = plainTextToSafeHtml(plainText.orEmpty()),
                isDark = isDark,
            )
    AndroidView(
        modifier = modifier,
        factory = { context ->
            createEmailWebView(
                context = context,
                allowRemoteContent = allowRemoteContent,
                inlineResources = inlineResources,
                onLinkClick = onLinkClick,
            )
        },
        update = { webView ->
            webView.webViewClient =
                EmailWebViewClient(allowRemoteContent, inlineResources, onLinkClick)
            webView.settings.applyImagePolicy(allowRemoteContent)
            val contentKey =
                EmailWebContentKey(
                    document = document,
                    allowRemoteContent = allowRemoteContent,
                    inlineResources = inlineResources,
                )
            if (webView.tag != contentKey) {
                webView.stopLoading()
                webView.tag = contentKey
                webView.loadDataWithBaseURL(
                    EMAIL_BASE_URL,
                    document,
                    HTML_MEDIA_TYPE,
                    EMAIL_TEXT_ENCODING,
                    null,
                )
            }
        },
        onRelease = { webView ->
            webView.stopLoading()
            webView.destroy()
        },
    )
}

@Composable
private fun EmailContentPreview(content: String, modifier: Modifier = Modifier) {
    Text(
        text = content,
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
        color = MaterialTheme.colorScheme.onSurface,
        style = MaterialTheme.typography.bodyLarge,
    )
}

@SuppressLint("SetJavaScriptEnabled") // JavaScript is explicitly disabled for untrusted mail.
@Suppress("DEPRECATION") // Explicitly disables legacy WebView file and database capabilities.
internal fun createEmailWebView(
    context: Context,
    allowRemoteContent: Boolean,
    inlineResources: Map<String, EmailInlineResource>,
    onLinkClick: (String) -> Unit,
): WebView = WebView(context).apply {
    setBackgroundColor(Color.TRANSPARENT)
    isVerticalScrollBarEnabled = true
    isHorizontalScrollBarEnabled = false
    settings.apply {
        javaScriptEnabled = false
        allowFileAccess = false
        allowContentAccess = false
        allowFileAccessFromFileURLs = false
        allowUniversalAccessFromFileURLs = false
        domStorageEnabled = false
        databaseEnabled = false
        setGeolocationEnabled(false)
        // Wide emails keep their natural layout and are zoomed out to fit;
        // the user can pinch to inspect details.
        useWideViewPort = true
        loadWithOverviewMode = true
        setSupportZoom(true)
        builtInZoomControls = true
        displayZoomControls = false
        textZoom = DEFAULT_TEXT_ZOOM
        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        safeBrowsingEnabled = true
        applyImagePolicy(allowRemoteContent)
    }
    webViewClient =
        EmailWebViewClient(allowRemoteContent, inlineResources, onLinkClick)
}

private fun WebSettings.applyImagePolicy(allowRemoteContent: Boolean) {
    loadsImagesAutomatically = true
    blockNetworkImage = !allowRemoteContent
}

private fun String.previewText(): String = replace(HTML_TAG_REGEX, " ")
    .replace("&nbsp;", " ")
    .replace("&amp;", "&")
    .replace(WHITESPACE_REGEX, " ")
    .trim()

private const val HTML_MEDIA_TYPE: String = "text/html"
private const val DEFAULT_TEXT_ZOOM: Int = 100
private val HTML_TAG_REGEX = Regex("<[^>]+>")
private val WHITESPACE_REGEX = Regex("\\s+")

private data class EmailWebContentKey(
    val document: String,
    val allowRemoteContent: Boolean,
    val inlineResources: Map<String, EmailInlineResource>,
)
