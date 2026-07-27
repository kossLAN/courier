package dev.kosslan.mail.core.jmap

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** Wire representation of an RFC 8621 submission identity. */
@Serializable
public data class IdentityDto(
    public val id: String,
    public val name: String,
    public val email: String,
    public val replyTo: List<EmailAddressDto>? = null,
    public val bcc: List<EmailAddressDto>? = null,
    public val textSignature: String? = null,
    public val htmlSignature: String? = null,
    public val mayDelete: Boolean = false,
)

/** Mutable fields accepted while creating a submission identity. */
@Serializable
public data class IdentityCreate(
    public val name: String,
    public val email: String,
    public val replyTo: List<EmailAddressDto>? = null,
    public val bcc: List<EmailAddressDto>? = null,
    public val textSignature: String? = null,
    public val htmlSignature: String? = null,
)

/** Partial mutable fields accepted while updating a submission identity. */
@Serializable
public data class IdentityPatch(
    public val name: String? = null,
    public val email: String? = null,
    public val replyTo: List<EmailAddressDto>? = null,
    public val bcc: List<EmailAddressDto>? = null,
    public val textSignature: String? = null,
    public val htmlSignature: String? = null,
)

@Serializable
internal data class IdentityGetArgs(val accountId: String, val ids: List<String>? = null)

@Serializable
internal data class IdentityGetResponse(
    val accountId: String = "",
    val state: String = "",
    val list: List<IdentityDto>,
    val notFound: List<String> = emptyList(),
)

internal data object IdentityGetMethod : JmapMethod<IdentityGetArgs, IdentityGetResponse> {
    override val name: String = "Identity/get"
    override val capability: String = JmapCapabilities.SUBMISSION
    override val argumentsSerializer = IdentityGetArgs.serializer()
    override val responseSerializer = IdentityGetResponse.serializer()
}

@Serializable
internal data class IdentitySetArgs(
    val accountId: String,
    val create: Map<String, IdentityCreate>? = null,
    val update: Map<String, IdentityPatch>? = null,
    val destroy: List<String>? = null,
)

@Serializable
internal data class IdentitySetResponse(
    val accountId: String = "",
    val oldState: String = "",
    val newState: String = "",
    val created: Map<String, IdentityDto> = emptyMap(),
    val updated: Map<String, JsonObject?> = emptyMap(),
    val destroyed: List<String> = emptyList(),
    val notCreated: Map<String, JsonObject> = emptyMap(),
    val notUpdated: Map<String, JsonObject> = emptyMap(),
    val notDestroyed: Map<String, JsonObject> = emptyMap(),
)

internal data object IdentitySetMethod : JmapMethod<IdentitySetArgs, IdentitySetResponse> {
    override val name: String = "Identity/set"
    override val capability: String = JmapCapabilities.SUBMISSION
    override val argumentsSerializer = IdentitySetArgs.serializer()
    override val responseSerializer = IdentitySetResponse.serializer()
}
