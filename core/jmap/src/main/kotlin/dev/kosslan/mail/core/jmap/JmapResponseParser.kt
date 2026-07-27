package dev.kosslan.mail.core.jmap

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Decodes and validates an RFC 8620 response against [request]. */
public fun decodeJmapResponse(json: Json, request: JmapRequest, body: String): JmapResponse {
    val root = json.parseResponseRoot(body)
    val slots = root.methodResponses().associate { it.toResponseSlot(request) }
    return JmapResponse(
        json = json,
        slots = slots,
        sessionState = root["sessionState"]?.jsonPrimitive?.content,
    )
}

private fun Json.parseResponseRoot(body: String): JsonObject = try {
    parseToJsonElement(body).jsonObject
} catch (error: SerializationException) {
    throw ProtocolException("JMAP response is not valid JSON", error)
} catch (error: IllegalArgumentException) {
    throw ProtocolException("JMAP response is not a JSON object", error)
}

private fun JsonObject.methodResponses(): JsonArray {
    val element =
        this["methodResponses"]
            ?: throw ProtocolException("JMAP response is missing methodResponses")
    return try {
        element.jsonArray
    } catch (error: IllegalArgumentException) {
        throw ProtocolException("JMAP methodResponses is not an array", error)
    }
}

private fun JsonElement.toResponseSlot(request: JmapRequest): Pair<String, ResponseSlot> {
    val tuple = responseTuple()
    val methodName = tuple[0].jsonPrimitive.content
    val payload = tuple[1].jsonObject
    val callId = tuple[2].jsonPrimitive.content
    val expected = request.requireCall(callId)
    validateResponseMethod(callId, expected.methodName, methodName)
    return callId to ResponseSlot(methodName, payload)
}

private fun JsonElement.responseTuple(): JsonArray {
    val tuple =
        try {
            jsonArray
        } catch (error: IllegalArgumentException) {
            throw ProtocolException("JMAP method response is not an array", error)
        }
    if (tuple.size != METHOD_RESPONSE_SIZE) {
        throw ProtocolException("JMAP method response must contain three values")
    }
    return tuple
}

private fun JmapRequest.requireCall(callId: String): JmapCall<*> = callsById[callId]
    ?: throw ProtocolException("Response references unknown call id $callId")

private fun validateResponseMethod(callId: String, expected: String, actual: String) {
    if (actual != ERROR_METHOD_NAME && actual != expected) {
        throw ProtocolException("Call $callId expected $expected but received $actual")
    }
}

private const val METHOD_RESPONSE_SIZE = 3
