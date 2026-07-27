package dev.kosslan.mail.core.jmap.stalwart

import dev.kosslan.mail.core.jmap.BlobUpload
import dev.kosslan.mail.core.jmap.ProtocolException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Parses both blob-upload response shapes emitted by Stalwart.
 *
 * Stalwart deployments represented by the RN behavioral reference at commit
 * `802e1e1c` returned either `{blobId,...}` or `{accountId:{blobId,...}}`;
 * the exact server versions were not recorded. This adapter keeps that
 * deviation out of the RFC-oriented blob transport.
 */
internal object BlobUploadResponse {
    fun parse(
        json: Json,
        body: String,
        accountId: String,
        fallbackSize: Long,
        fallbackType: String,
    ): BlobUpload {
        val root = json.parseObject(body)
        val payload =
            if (root.string("blobId") != null) {
                root
            } else {
                root[accountId] as? JsonObject
            }
        val blobId =
            payload?.string("blobId")
                ?: throw ProtocolException("Blob upload response did not include a blobId")
        return BlobUpload(
            blobId = blobId,
            size = payload.long("size") ?: fallbackSize,
            type = payload.string("type").orEmpty().ifBlank { fallbackType },
        )
    }

    private fun JsonObject.string(name: String): String? = this[name]?.jsonPrimitive?.contentOrNull

    private fun JsonObject.long(name: String): Long? = this[name]?.jsonPrimitive?.longOrNull

    private fun Json.parseObject(body: String): JsonObject = try {
        parseToJsonElement(body).jsonObject
    } catch (error: SerializationException) {
        throw ProtocolException("Blob upload response is not valid JSON", error)
    } catch (error: IllegalArgumentException) {
        throw ProtocolException("Blob upload response is not a JSON object", error)
    }
}
