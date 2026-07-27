package dev.kosslan.mail.core.ui

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@Suppress("DEPRECATION") // Verifies the legacy WebView capabilities remain explicitly disabled.
class EmailWebViewTest {
    private val webView =
        createEmailWebView(
            context = ApplicationProvider.getApplicationContext<Context>(),
            allowRemoteContent = false,
            inlineResources = emptyMap(),
            onLinkClick = {},
        )

    @After
    fun tearDown() {
        webView.destroy()
    }

    @Test
    fun `renderer disables script and local content capabilities`() {
        assertFalse(webView.settings.javaScriptEnabled)
        assertFalse(webView.settings.allowFileAccess)
        assertFalse(webView.settings.allowContentAccess)
        assertFalse(webView.settings.allowFileAccessFromFileURLs)
        assertFalse(webView.settings.allowUniversalAccessFromFileURLs)
        assertFalse(webView.settings.domStorageEnabled)
        assertFalse(webView.settings.databaseEnabled)
        assertTrue(webView.settings.useWideViewPort)
        assertTrue(webView.settings.loadWithOverviewMode)
        assertEquals(100, webView.settings.textZoom)
    }

    @Test
    fun `renderer blocks network images until remote content is allowed`() {
        assertTrue(webView.settings.blockNetworkImage)
        val allowed =
            createEmailWebView(
                context = ApplicationProvider.getApplicationContext<Context>(),
                allowRemoteContent = true,
                inlineResources = emptyMap(),
                onLinkClick = {},
            )

        try {
            assertFalse(allowed.settings.blockNetworkImage)
            assertTrue(allowed.settings.loadsImagesAutomatically)
        } finally {
            allowed.destroy()
        }
    }

    @Test
    fun `blocked remote request receives an empty response`() {
        var fetched = false
        val client =
            EmailWebViewClient(
                allowRemoteContent = false,
                inlineResources = emptyMap(),
                onLinkClick = {},
                remoteImageFetcher = {
                    fetched = true
                    WebResourceResponse("image/png", null, byteArrayOf(1).inputStream())
                },
            )

        val response = client.interceptRequest(Uri.parse("https://tracker.example/pixel.png"))

        assertFalse(fetched)
        assertArrayEquals(ByteArray(0), response?.data?.readBytes())
    }

    @Test
    fun `allowed remote request is fetched through the app process`() {
        val expected = byteArrayOf(7, 8, 9)
        val client =
            EmailWebViewClient(
                allowRemoteContent = true,
                inlineResources = emptyMap(),
                onLinkClick = {},
                remoteImageFetcher = {
                    WebResourceResponse(
                        "image/jpeg",
                        null,
                        expected.inputStream(),
                    )
                },
            )

        val response = client.interceptRequest(Uri.parse("https://images.example/photo.jpg"))

        assertEquals("image/jpeg", response?.mimeType)
        assertArrayEquals(expected, response?.data?.readBytes())
    }

    @Test
    fun `cid request is served from the inline cache`() {
        val expected = byteArrayOf(1, 2, 3)
        val client =
            EmailWebViewClient(
                allowRemoteContent = false,
                inlineResources =
                    mapOf(
                        "logo@example" to EmailInlineResource("image/png", expected),
                    ),
                onLinkClick = {},
            )

        val response = client.interceptRequest(Uri.parse("cid:logo@example"))

        assertArrayEquals(expected, response?.data?.readBytes())
    }

    @Test
    fun `cid request matches angle bracket attachment identifiers`() {
        val expected = byteArrayOf(4, 5, 6)
        val client =
            EmailWebViewClient(
                allowRemoteContent = false,
                inlineResources =
                    mapOf(
                        "<logo@example>" to EmailInlineResource("image/png", expected),
                    ),
                onLinkClick = {},
            )

        val response = client.interceptRequest(Uri.parse("cid:logo@example"))

        assertArrayEquals(expected, response?.data?.readBytes())
    }

    @Test
    fun `local and active content requests receive an empty response`() {
        val client = webView.webViewClient as EmailWebViewClient
        val attacks =
            listOf(
                "file:///data/data/dev.kosslan.mail/databases/mail.db",
                "content://dev.kosslan.mail.private/credentials",
                "javascript:alert(1)",
                "intent://attacker.example/#Intent;scheme=https;end",
                "data:image/svg+xml,<svg><script>alert(1)</script></svg>",
            )

        attacks.forEach { attack ->
            val response = client.interceptRequest(Uri.parse(attack))
            assertArrayEquals(attack, ByteArray(0), response?.data?.readBytes())
        }
    }

    @Test
    fun `navigation delegates only safe external schemes`() {
        val delegated = mutableListOf<String>()
        val client =
            EmailWebViewClient(
                allowRemoteContent = false,
                inlineResources = emptyMap(),
                onLinkClick = delegated::add,
            )
        val links =
            listOf(
                "https://example.com" to true,
                "mailto:person@example.com" to true,
                "tel:+15555550123" to true,
                "intent://attacker.example/#Intent;scheme=https;end" to false,
                "file:///data/local/tmp/secret" to false,
                "javascript:alert(1)" to false,
            )

        links.forEach { (url, _) ->
            assertTrue(client.shouldOverrideUrlLoading(null, request(url)))
        }

        assertEquals(
            links.filter { it.second }.map { it.first },
            delegated,
        )
    }

    @Test
    fun `cid cache rejects active media types`() {
        val client =
            EmailWebViewClient(
                allowRemoteContent = false,
                inlineResources =
                    mapOf(
                        "active@example" to
                            EmailInlineResource("image/svg+xml", "<svg/>".encodeToByteArray()),
                    ),
                onLinkClick = {},
            )

        val response = client.interceptRequest(Uri.parse("cid:active@example"))

        assertArrayEquals(ByteArray(0), response?.data?.readBytes())
    }
}

private fun request(url: String): WebResourceRequest = object : WebResourceRequest {
    override fun getUrl(): Uri = Uri.parse(url)

    override fun isForMainFrame(): Boolean = true

    override fun isRedirect(): Boolean = false

    override fun hasGesture(): Boolean = true

    override fun getMethod(): String = "GET"

    override fun getRequestHeaders(): Map<String, String> = emptyMap()
}
