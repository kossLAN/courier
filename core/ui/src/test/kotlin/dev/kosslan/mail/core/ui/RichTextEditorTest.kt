package dev.kosslan.mail.core.ui

import android.content.Context
import android.webkit.JavascriptInterface
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@Suppress("DEPRECATION") // Verifies every legacy WebView access path remains disabled.
class RichTextEditorTest {
    @Test
    fun `compose editor enables only isolated javascript and blocks external access`() {
        val webView =
            createRichTextEditorWebView(
                ApplicationProvider.getApplicationContext<Context>(),
                DefaultRichTextEditorController("<p>Draft</p>"),
            )

        assertTrue(webView.settings.javaScriptEnabled)
        assertFalse(webView.settings.allowFileAccess)
        assertFalse(webView.settings.allowContentAccess)
        assertFalse(webView.settings.allowFileAccessFromFileURLs)
        assertFalse(webView.settings.allowUniversalAccessFromFileURLs)
        assertTrue(webView.settings.blockNetworkLoads)
        assertFalse(webView.settings.domStorageEnabled)
        assertFalse(webView.settings.databaseEnabled)
    }

    @Test
    fun `bridge method keeps the jvm name the page javascript calls`() {
        val bridgeMethods =
            DefaultRichTextEditorController::class.java.declaredMethods
                .filter { it.isAnnotationPresent(JavascriptInterface::class.java) }
                .map { it.name }

        assertEquals(listOf("postMessage"), bridgeMethods)
    }

    @Test
    fun `selection bridge publishes formatting state`() {
        val controller = DefaultRichTextEditorController("")

        controller.postMessage(
            """
            {
              "type":"selection",
              "payload":{
                "bold":true,
                "italic":false,
                "underline":true,
                "strikeThrough":false,
                "ul":true,
                "ol":false,
                "blockquote":false,
                "h1":false,
                "h2":true,
                "alignLeft":false,
                "alignCenter":true,
                "alignRight":false,
                "link":true
              }
            }
            """.trimIndent(),
        )

        val selection = controller.selection.value
        assertTrue(selection.bold)
        assertTrue(selection.underline)
        assertTrue(selection.unorderedList)
        assertTrue(selection.heading2)
        assertTrue(selection.alignCenter)
        assertTrue(selection.link)
    }
}
