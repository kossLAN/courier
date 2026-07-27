package dev.kosslan.mail.core.jmap

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject

/**
 * Describes one typed JMAP method.
 *
 * @param Args request argument type
 * @param Response successful response type
 */
public interface JmapMethod<Args, Response> {
    /** Wire method name, such as `Email/get`. */
    public val name: String

    /** Capability required by this method. */
    public val capability: String

    /** Serializer for request arguments. */
    public val argumentsSerializer: KSerializer<Args>

    /** Serializer for a successful method response. */
    public val responseSerializer: KSerializer<Response>
}

/**
 * RFC 8620 result reference used in a `#property` argument.
 *
 * @property resultOf call id whose response should be referenced
 * @property name method name of the referenced call
 * @property path JSON Pointer into the referenced response
 */
@Serializable
public data class ResultReference(
    public val resultOf: String,
    public val name: String,
    public val path: String,
)

/**
 * Typed handle for a method call in one request.
 *
 * @param Response successful response type
 */
public class JmapCall<Response> internal constructor(
    /** Sequential request-local call id. */
    public val callId: String,
    /** Wire method name. */
    public val methodName: String,
    internal val responseSerializer: KSerializer<Response>,
) {
    /** Builds an RFC 8620 back-reference to [path] in this call's response. */
    public fun ref(path: String): ResultReference = ResultReference(
        resultOf = callId,
        name = methodName,
        path = path,
    )
}

internal data class EncodedCall(val handle: JmapCall<*>, val arguments: JsonElement)

/** Immutable encoded JMAP request and its response type registry. */
public class JmapRequest internal constructor(
    /** Ordered capability union for the request. */
    public val using: List<String>,
    internal val calls: List<EncodedCall>,
) {
    internal val callsById: Map<String, JmapCall<*>> = calls.associate {
        it.handle.callId to
            it.handle
    }
}

/** Builder that assigns call ids and collects method capabilities. */
public class JmapRequestBuilder(private val json: Json = JmapJson.default) {
    private val capabilities: LinkedHashSet<String> = linkedSetOf(JmapCapabilities.CORE)
    private val calls: MutableList<EncodedCall> = mutableListOf()

    /** Adds a capability needed by arguments or properties rather than a method name. */
    public fun useCapability(capability: String) {
        capabilities += capability
    }

    /**
     * Adds one typed method call.
     *
     * @return a handle usable for response decoding and back-references
     */
    public fun <Args, Response> call(
        method: JmapMethod<Args, Response>,
        arguments: Args,
    ): JmapCall<Response> {
        capabilities += method.capability
        val handle =
            JmapCall(
                callId = calls.size.toString(),
                methodName = method.name,
                responseSerializer = method.responseSerializer,
            )
        calls +=
            EncodedCall(
                handle = handle,
                arguments = json.encodeToJsonElement(method.argumentsSerializer, arguments),
            )
        return handle
    }

    /** Produces the immutable request represented by this builder. */
    public fun build(): JmapRequest = JmapRequest(
        using = capabilities.toList(),
        calls = calls.toList(),
    )
}

/** Encodes [request] into the RFC 8620 JSON request envelope. */
public fun requestJson(request: JmapRequest): JsonObject = buildJsonObject {
    put(
        "using",
        JsonArray(request.using.map(::JsonPrimitive)),
    )
    put(
        "methodCalls",
        buildJsonArray {
            request.calls.forEach { call ->
                add(
                    buildJsonArray {
                        add(JsonPrimitive(call.handle.methodName))
                        add(call.arguments)
                        add(JsonPrimitive(call.handle.callId))
                    },
                )
            }
        },
    )
}
