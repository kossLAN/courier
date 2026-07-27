package dev.kosslan.mail.core.jmap.stalwart

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/**
 * Normalizes Stalwart's explicit `null` folder media type.
 *
 * Stalwart v0.16.7 returns `"type": null` for real blob-less folders even
 * though FileNode's media type is a string. The domain keeps a non-null type
 * so downstream code never has to special-case that wire shape.
 */
public object FileNodeMediaTypeSerializer : KSerializer<String> {
    override val descriptor: SerialDescriptor = String.serializer().nullable.descriptor

    @OptIn(ExperimentalSerializationApi::class)
    override fun deserialize(decoder: Decoder): String =
        decoder.decodeNullableSerializableValue(String.serializer()) ?: DEFAULT_MEDIA_TYPE

    override fun serialize(encoder: Encoder, value: String) {
        encoder.encodeString(value)
    }
}

private const val DEFAULT_MEDIA_TYPE = "application/octet-stream"
