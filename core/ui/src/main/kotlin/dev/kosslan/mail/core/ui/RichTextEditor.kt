package dev.kosslan.mail.core.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.kosslan.mail.lib.emailhtml.EditorColorPalette
import dev.kosslan.mail.lib.emailhtml.EditorHtmlOptions
import dev.kosslan.mail.lib.emailhtml.MIN_EDITOR_HEIGHT
import dev.kosslan.mail.lib.emailhtml.buildEditorHtml
import java.io.ByteArrayInputStream

/**
 * Rich HTML compose editor with JavaScript isolated to its app-generated page.
 *
 * The document never receives arbitrary script, cannot access files, content
 * providers, or the network, and reports every edit through [controller].
 */
@Composable
public fun RichTextEditor(
    documentId: String,
    initialHtml: String,
    placeholder: String,
    controller: RichTextEditorController,
    modifier: Modifier = Modifier,
    onHtmlChange: (String) -> Unit = {},
) {
    val latestOnHtmlChange by rememberUpdatedState(onHtmlChange)
    var editorHeight by remember(documentId) { mutableIntStateOf(MIN_EDITOR_HEIGHT) }
    val colors = editorColors()
    val document =
        remember(documentId, colors) {
            buildEditorHtml(
                EditorHtmlOptions(
                    initialHtml = initialHtml,
                    placeholder = placeholder,
                    colors = colors,
                ),
            )
        }
    if (LocalInspectionMode.current) {
        RichTextEditorPreview(
            text = initialHtml.previewText().ifBlank { placeholder },
            modifier = modifier,
        )
        return
    }
    val implementation = controller as? DefaultRichTextEditorController
    checkNotNull(implementation) { "Unsupported RichTextEditorController implementation" }
    AndroidView(
        modifier =
            modifier
                .fillMaxWidth()
                .height(editorHeight.coerceAtLeast(MIN_EDITOR_HEIGHT).dp),
        factory = { context ->
            createRichTextEditorWebView(context, implementation).also { webView ->
                implementation.attach(
                    webView = webView,
                    onHtmlChange = { html -> latestOnHtmlChange(html) },
                    onHeightChange = { height -> editorHeight = height },
                )
                webView.loadDataWithBaseURL(
                    null,
                    document,
                    HTML_MEDIA_TYPE,
                    UTF_8,
                    null,
                )
            }
        },
        update = { webView ->
            implementation.attach(
                webView = webView,
                onHtmlChange = { html -> latestOnHtmlChange(html) },
                onHeightChange = { height -> editorHeight = height },
            )
        },
        onRelease = { webView ->
            implementation.detach(webView)
            webView.removeJavascriptInterface(JAVASCRIPT_BRIDGE)
            webView.stopLoading()
            webView.destroy()
        },
    )
}

@SuppressLint("SetJavaScriptEnabled") // JavaScript is enabled only for the isolated local editor.
@Suppress("DEPRECATION") // Explicitly disables legacy WebView file and database capabilities.
internal fun createRichTextEditorWebView(
    context: Context,
    controller: DefaultRichTextEditorController,
): WebView = WebView(context).apply {
    setBackgroundColor(Color.TRANSPARENT)
    isVerticalScrollBarEnabled = false
    isHorizontalScrollBarEnabled = false
    settings.apply {
        javaScriptEnabled = true
        allowFileAccess = false
        allowContentAccess = false
        allowFileAccessFromFileURLs = false
        allowUniversalAccessFromFileURLs = false
        blockNetworkLoads = true
        domStorageEnabled = false
        databaseEnabled = false
        setGeolocationEnabled(false)
        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        safeBrowsingEnabled = true
    }
    addJavascriptInterface(controller, JAVASCRIPT_BRIDGE)
    webViewClient = RichTextEditorWebViewClient()
}

internal class RichTextEditorWebViewClient : WebViewClient() {
    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest): Boolean =
        true

    override fun shouldInterceptRequest(
        view: WebView?,
        request: WebResourceRequest,
    ): WebResourceResponse? =
        if (request.url.isExternalEditorRequest()) emptyEditorResponse() else null
}

@Composable
private fun RichTextEditorPreview(text: String, modifier: Modifier = Modifier) {
    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .height(MIN_EDITOR_HEIGHT.dp)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(16.dp),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@Composable
private fun editorColors(): EditorColorPalette {
    val colors = MaterialTheme.colorScheme
    return EditorColorPalette(
        background = colors.surface.toCssColor(),
        text = colors.onSurface.toCssColor(),
        textMuted = colors.onSurfaceVariant.copy(alpha = 0.6f).toCssColor(),
        textSecondary = colors.onSurfaceVariant.toCssColor(),
        border = colors.outlineVariant.toCssColor(),
        primary = colors.primary.toCssColor(),
        surfaceActive = colors.surfaceVariant.toCssColor(),
    )
}

private fun androidx.compose.ui.graphics.Color.toCssColor(): String =
    "#${(toArgb() and RGB_MASK).toString(HEX_RADIX).padStart(CSS_COLOR_DIGITS, '0')}"

private fun Uri.isExternalEditorRequest(): Boolean = scheme.equals("http", ignoreCase = true) ||
    scheme.equals("https", ignoreCase = true) ||
    scheme.equals("file", ignoreCase = true) ||
    scheme.equals("content", ignoreCase = true)

private fun emptyEditorResponse(): WebResourceResponse = WebResourceResponse(
    "text/plain",
    UTF_8,
    ByteArrayInputStream(ByteArray(0)),
)

private fun String.previewText(): String =
    replace(HTML_TAG_REGEX, " ").replace(WHITESPACE_REGEX, " ").trim()

@Preview(name = "Rich text editor light", showBackground = true)
@Composable
private fun RichTextEditorLightPreview() {
    MailTheme(darkTheme = false) {
        RichTextEditorPreview("Hello from a rich-text draft.")
    }
}

@Preview(name = "Rich text editor dark", showBackground = true)
@Composable
private fun RichTextEditorDarkPreview() {
    MailTheme(darkTheme = true) {
        RichTextEditorPreview("Hello from a rich-text draft.")
    }
}

private const val JAVASCRIPT_BRIDGE = "AndroidEditor"
private const val HTML_MEDIA_TYPE = "text/html"
private const val UTF_8 = "utf-8"
private const val RGB_MASK = 0xFFFFFF
private const val HEX_RADIX = 16
private const val CSS_COLOR_DIGITS = 6
private val HTML_TAG_REGEX = Regex("<[^>]+>")
private val WHITESPACE_REGEX = Regex("\\s+")
