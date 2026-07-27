package dev.kosslan.mail.core.ui

import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.ByteArrayInputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Enforces the reader's navigation, inline-resource, and remote-image policy.
 *
 * Keeping request handling outside the composable makes the security boundary independently
 * testable while the WebView itself remains locked down.
 */
internal class EmailWebViewClient(
    private val allowRemoteContent: Boolean,
    inlineResources: Map<String, EmailInlineResource>,
    private val onLinkClick: (String) -> Unit,
    private val remoteImageFetcher: RemoteImageFetcher = PlatformRemoteImageFetcher,
) : WebViewClient() {
    private val normalizedInlineResources =
        inlineResources.mapKeys { (contentId, _) -> contentId.normalizedContentId() }

    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest): Boolean {
        if (request.isForMainFrame && request.url.isSafeExternalLink()) {
            onLinkClick(request.url.toString())
        }
        return true
    }

    override fun shouldInterceptRequest(
        view: WebView?,
        request: WebResourceRequest,
    ): WebResourceResponse? = interceptRequest(request.url)

    internal fun interceptRequest(uri: Uri): WebResourceResponse? = when {
        uri.scheme.equals(CID_SCHEME, ignoreCase = true) -> inlineResponse(uri)
        uri.host.equals(EMAIL_BASE_HOST, ignoreCase = true) -> emptyResponse()
        uri.isRemote() && !allowRemoteContent -> emptyResponse()
        uri.isRemote() -> remoteImageFetcher.fetch(uri)
        uri.isSafeRasterDataUri() -> null
        uri.toString().equals(ABOUT_BLANK, ignoreCase = true) -> null
        else -> emptyResponse()
    }

    private fun inlineResponse(uri: Uri): WebResourceResponse {
        val contentId = uri.schemeSpecificPart.normalizedContentId()
        val resource = normalizedInlineResources[contentId]
        return if (
            resource == null ||
            resource.mediaType.normalizedMediaType() !in SAFE_RASTER_MEDIA_TYPES
        ) {
            emptyResponse()
        } else {
            WebResourceResponse(
                resource.mediaType,
                null,
                ByteArrayInputStream(resource.bytes),
            )
        }
    }
}

internal fun interface RemoteImageFetcher {
    fun fetch(uri: Uri): WebResourceResponse
}

private object PlatformRemoteImageFetcher : RemoteImageFetcher {
    override fun fetch(uri: Uri): WebResourceResponse {
        val connection =
            try {
                URL(uri.toString()).openConnection() as HttpURLConnection
            } catch (_: IOException) {
                return emptyResponse()
            }
        return try {
            connection.connectTimeout = REMOTE_IMAGE_CONNECT_TIMEOUT_MILLIS
            connection.readTimeout = REMOTE_IMAGE_READ_TIMEOUT_MILLIS
            connection.instanceFollowRedirects = true
            connection.useCaches = true
            connection.setRequestProperty("Accept", SAFE_IMAGE_ACCEPT_HEADER)
            connection.setRequestProperty("User-Agent", REMOTE_IMAGE_USER_AGENT)
            val statusCode = connection.responseCode
            val mediaType = connection.contentType?.normalizedMediaType()
            if (
                statusCode !in HTTP_SUCCESS_RANGE ||
                mediaType !in SAFE_RASTER_MEDIA_TYPES
            ) {
                connection.disconnect()
                emptyResponse()
            } else {
                val contentLength = connection.contentLengthLong
                val headers =
                    buildMap {
                        put(CONTENT_TYPE_HEADER, mediaType)
                        put(ACCESS_CONTROL_ALLOW_ORIGIN_HEADER, WILDCARD_ORIGIN)
                        if (contentLength >= 0) {
                            put(CONTENT_LENGTH_HEADER, contentLength.toString())
                        }
                    }
                WebResourceResponse(
                    mediaType,
                    null,
                    HTTP_OK,
                    HTTP_OK_REASON,
                    headers,
                    DisconnectingInputStream(connection.inputStream, connection),
                )
            }
        } catch (_: IOException) {
            connection.disconnect()
            emptyResponse()
        } catch (_: SecurityException) {
            connection.disconnect()
            emptyResponse()
        }
    }
}

private class DisconnectingInputStream(
    input: InputStream,
    private val connection: HttpURLConnection,
) : FilterInputStream(input) {
    override fun close() {
        try {
            super.close()
        } finally {
            connection.disconnect()
        }
    }
}

private fun Uri.isRemote(): Boolean = scheme.equals(HTTP_SCHEME, ignoreCase = true) ||
    scheme.equals(HTTPS_SCHEME, ignoreCase = true)

private fun Uri.isSafeExternalLink(): Boolean = scheme?.lowercase() in SAFE_EXTERNAL_LINK_SCHEMES

private fun Uri.isSafeRasterDataUri(): Boolean = scheme.equals(DATA_SCHEME, ignoreCase = true) &&
    schemeSpecificPart.normalizedMediaType() in SAFE_RASTER_MEDIA_TYPES

private fun String.normalizedMediaType(): String =
    substringBefore(';').substringBefore(',').trim().lowercase()

private fun String.normalizedContentId(): String =
    trim().removePrefix("//").removePrefix("cid:").removePrefix("<").removeSuffix(">")

private fun emptyResponse(): WebResourceResponse = WebResourceResponse(
    EMPTY_MEDIA_TYPE,
    EMAIL_TEXT_ENCODING,
    ByteArrayInputStream(ByteArray(0)),
)

internal const val EMAIL_BASE_URL: String = "https://email.invalid/"
internal const val EMAIL_TEXT_ENCODING: String = "utf-8"
private const val EMAIL_BASE_HOST: String = "email.invalid"
private const val CID_SCHEME: String = "cid"
private const val DATA_SCHEME: String = "data"
private const val HTTP_SCHEME: String = "http"
private const val HTTPS_SCHEME: String = "https"
private const val ABOUT_BLANK: String = "about:blank"
private const val EMPTY_MEDIA_TYPE: String = "text/plain"
private const val REMOTE_IMAGE_CONNECT_TIMEOUT_MILLIS: Int = 10_000
private const val REMOTE_IMAGE_READ_TIMEOUT_MILLIS: Int = 15_000
private const val SAFE_IMAGE_ACCEPT_HEADER: String =
    "image/avif,image/webp,image/png,image/jpeg,image/gif,image/bmp,image/x-icon"
private const val REMOTE_IMAGE_USER_AGENT: String =
    "Mozilla/5.0 (Linux; Android) AppleWebKit/537.36 Mobile Safari/537.36"
private const val HTTP_OK: Int = 200
private const val HTTP_OK_REASON: String = "OK"
private const val CONTENT_TYPE_HEADER: String = "Content-Type"
private const val CONTENT_LENGTH_HEADER: String = "Content-Length"
private const val ACCESS_CONTROL_ALLOW_ORIGIN_HEADER: String = "Access-Control-Allow-Origin"
private const val WILDCARD_ORIGIN: String = "*"
private val HTTP_SUCCESS_RANGE = 200..299
private val SAFE_EXTERNAL_LINK_SCHEMES = setOf("http", "https", "mailto", "tel", "sms")
private val SAFE_RASTER_MEDIA_TYPES =
    setOf(
        "image/png",
        "image/gif",
        "image/jpeg",
        "image/webp",
        "image/avif",
        "image/bmp",
        "image/x-icon",
        "image/vnd.microsoft.icon",
    )
