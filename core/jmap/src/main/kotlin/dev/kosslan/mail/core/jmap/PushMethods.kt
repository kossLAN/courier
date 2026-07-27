package dev.kosslan.mail.core.jmap

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** Wire representation of an RFC 8620 push subscription visible to clients. */
@Serializable
public data class PushSubscriptionDto(
    public val id: String,
    public val deviceClientId: String,
    public val expires: String? = null,
    public val types: List<String> = emptyList(),
)

@Serializable
internal data class PushSubscriptionCreate(
    val deviceClientId: String,
    val url: String,
    val types: List<String>,
    val expires: String? = null,
)

@Serializable
internal data class PushSubscriptionPatch(
    val expires: String? = null,
    val types: List<String>? = null,
    val verificationCode: String? = null,
)

@Serializable
internal data class PushSubscriptionCreated(val id: String)

@Serializable
internal data class PushSubscriptionGetArgs(val ids: List<String>? = null)

@Serializable
internal data class PushSubscriptionGetResponse(
    val state: String = "",
    val list: List<PushSubscriptionDto>,
    val notFound: List<String> = emptyList(),
)

internal data object PushSubscriptionGetMethod :
    JmapMethod<PushSubscriptionGetArgs, PushSubscriptionGetResponse> {
    override val name: String = "PushSubscription/get"
    override val capability: String = JmapCapabilities.CORE
    override val argumentsSerializer = PushSubscriptionGetArgs.serializer()
    override val responseSerializer = PushSubscriptionGetResponse.serializer()
}

@Serializable
internal data class PushSubscriptionSetArgs(
    val create: Map<String, PushSubscriptionCreate>? = null,
    val update: Map<String, PushSubscriptionPatch>? = null,
    val destroy: List<String>? = null,
)

@Serializable
internal data class PushSubscriptionSetResponse(
    val oldState: String = "",
    val newState: String = "",
    val created: Map<String, PushSubscriptionCreated> = emptyMap(),
    val updated: Map<String, JsonObject?> = emptyMap(),
    val destroyed: List<String> = emptyList(),
    val notCreated: Map<String, JsonObject> = emptyMap(),
    val notUpdated: Map<String, JsonObject> = emptyMap(),
    val notDestroyed: Map<String, JsonObject> = emptyMap(),
)

internal data object PushSubscriptionSetMethod :
    JmapMethod<PushSubscriptionSetArgs, PushSubscriptionSetResponse> {
    override val name: String = "PushSubscription/set"
    override val capability: String = JmapCapabilities.CORE
    override val argumentsSerializer = PushSubscriptionSetArgs.serializer()
    override val responseSerializer = PushSubscriptionSetResponse.serializer()
}
