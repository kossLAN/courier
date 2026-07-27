package dev.kosslan.mail.core.jmap

import dev.kosslan.mail.core.jmap.stalwart.BlobUploadResponse
import java.nio.charset.StandardCharsets
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** Blob upload and URL-template operations bound to one [JmapClient]. */
public class BlobClient(
    private val jmapClient: JmapClient,
    private val json: Json = JmapJson.default,
) {
    /**
     * Uploads [bytes] with an explicit content length.
     *
     * Stalwart behind nginx rejects chunked uploads, so this transport always
     * sends the known byte count even though OkHttp can infer it.
     */
    public suspend fun upload(
        bytes: ByteArray,
        type: String,
        accountId: String = jmapClient.accountId,
    ): BlobUpload {
        val session = checkNotNull(jmapClient.currentSession) { "Not connected" }
        val mediaType = type.ifBlank { DEFAULT_MEDIA_TYPE }
        val uploadUrl =
            session.uploadUrl.replace(
                ACCOUNT_ID_TEMPLATE,
                encodeTemplateValue(accountId),
            )
        val request =
            Request
                .Builder()
                .url(uploadUrl)
                .header(CONTENT_LENGTH, bytes.size.toString())
                .post(bytes.toRequestBody(mediaType.toMediaType()))
                .build()
        return jmapClient.executeHttp(request).use { response ->
            response.requireBlobSuccess("upload")
            BlobUploadResponse.parse(
                json = json,
                body = response.body.string(),
                accountId = accountId,
                fallbackSize = bytes.size.toLong(),
                fallbackType = mediaType,
            )
        }
    }

    /** Expands the session's RFC 6570 level-one blob download template. */
    public fun downloadUrl(
        blobId: String,
        name: String = DEFAULT_DOWNLOAD_NAME,
        type: String = DEFAULT_MEDIA_TYPE,
        accountId: String = jmapClient.accountId,
    ): String {
        val template = checkNotNull(jmapClient.currentSession?.downloadUrl) { "Not connected" }
        return template
            .replace(ACCOUNT_ID_TEMPLATE, encodeTemplateValue(accountId))
            .replace(BLOB_ID_TEMPLATE, encodeTemplateValue(blobId))
            .replace(NAME_TEMPLATE, encodeTemplateValue(name))
            .replace(TYPE_TEMPLATE, encodeTemplateValue(type))
    }

    /** Downloads authenticated blob bytes through the session URL template. */
    public suspend fun download(
        blobId: String,
        name: String = DEFAULT_DOWNLOAD_NAME,
        type: String = DEFAULT_MEDIA_TYPE,
        accountId: String = jmapClient.accountId,
    ): ByteArray {
        val request =
            Request
                .Builder()
                .url(downloadUrl(blobId, name, type, accountId))
                .get()
                .build()
        return jmapClient.executeHttp(request).use { response ->
            response.requireBlobSuccess("download")
            response.body.bytes()
        }
    }
}

private fun okhttp3.Response.requireBlobSuccess(operation: String) {
    if (code == HTTP_UNAUTHORIZED) {
        throw AuthenticationException("Session expired")
    }
    if (!isSuccessful) {
        throw NetworkException("Blob $operation failed: $code")
    }
}

private fun encodeTemplateValue(value: String): String {
    val bytes = value.toByteArray(StandardCharsets.UTF_8)
    return buildString {
        bytes.forEach { byte ->
            val unsigned = byte.toInt() and BYTE_MASK
            val character = unsigned.toChar()
            if (character.isTemplateSafe()) {
                append(character)
            } else {
                append('%')
                append(HEX_DIGITS[unsigned ushr HEX_SHIFT])
                append(HEX_DIGITS[unsigned and HEX_MASK])
            }
        }
    }
}

private fun Char.isTemplateSafe(): Boolean = isLetterOrDigit() || this in "-_.!~*'()"

private const val CONTENT_LENGTH = "Content-Length"
private const val ACCOUNT_ID_TEMPLATE = "{accountId}"
private const val BLOB_ID_TEMPLATE = "{blobId}"
private const val NAME_TEMPLATE = "{name}"
private const val TYPE_TEMPLATE = "{type}"
private const val DEFAULT_DOWNLOAD_NAME = "download"
private const val DEFAULT_MEDIA_TYPE = "application/octet-stream"
private const val HTTP_UNAUTHORIZED = 401
private const val BYTE_MASK = 0xff
private const val HEX_SHIFT = 4
private const val HEX_MASK = 0x0f
private const val HEX_DIGITS = "0123456789ABCDEF"
