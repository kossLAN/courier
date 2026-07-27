package dev.kosslan.mail.core.jmap

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonPrimitive

internal data class ResponseSlot(val methodName: String, val payload: JsonObject)

/** Decoded JMAP response whose individual slots retain their declared types. */
public class JmapResponse internal constructor(
    private val json: Json,
    private val slots: Map<String, ResponseSlot>,
    /** Optional state of the session after processing the request. */
    public val sessionState: String?,
) {
    /**
     * Reads and decodes the response for [call].
     *
     * A method-level `error` tuple is raised here so unrelated successful
     * calls in the same response remain readable.
     */
    public operator fun <Response> get(call: JmapCall<Response>): Response {
        val slot = slots.requireSlot(call.callId)
        slot.raiseMethodError()
        return json.decodeSlot(call, slot)
    }
}

private fun Map<String, ResponseSlot>.requireSlot(callId: String): ResponseSlot =
    this[callId] ?: throw ProtocolException("Missing response for call $callId")

private fun ResponseSlot.raiseMethodError() {
    if (methodName == ERROR_METHOD_NAME) {
        throw payload.toMethodError()
    }
}

private fun <Response> Json.decodeSlot(call: JmapCall<Response>, slot: ResponseSlot): Response =
    try {
        decodeFromJsonElement(call.responseSerializer, slot.payload)
    } catch (error: SerializationException) {
        throw ProtocolException(
            "Could not decode ${call.methodName} response",
            error,
        )
    }

private fun JsonObject.toMethodError(): MethodErrorException {
    val type =
        this["type"]?.jsonPrimitive?.content
            ?: throw ProtocolException("JMAP method error is missing type")
    return MethodErrorException(
        type = type,
        description = this["description"]?.jsonPrimitive?.content,
        properties = this,
    )
}

internal const val ERROR_METHOD_NAME: String = "error"
