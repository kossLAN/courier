package dev.kosslan.mail.core.jmap

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** RFC 9661 script summary. */
@Serializable
public data class SieveScriptDto(
    public val id: String,
    public val name: String? = null,
    public val blobId: String,
    public val isActive: Boolean,
)

/** Sieve account limits advertised in the session document. */
public data class SieveCapabilitiesDto(
    public val implementation: String,
    public val maxSizeScriptName: Long?,
    public val maxSizeScript: Long?,
    public val maxNumberScripts: Long?,
    public val maxNumberRedirects: Long?,
    public val sieveExtensions: List<String>,
    public val notificationMethods: List<String>,
    public val externalLists: List<String>,
)

/** Result of server-side SieveScript/validate. */
public data class SieveValidationDto(
    public val isValid: Boolean,
    public val errors: List<String> = emptyList(),
)

/** Singleton RFC 8621 vacation response. */
@Serializable
public data class VacationResponseDto(
    public val id: String = VACATION_SINGLETON_ID,
    public val isEnabled: Boolean = false,
    public val fromDate: String? = null,
    public val toDate: String? = null,
    public val subject: String? = null,
    public val textBody: String? = null,
    public val htmlBody: String? = null,
)

@Serializable
internal data class SieveScriptGetArgs(val accountId: String)

@Serializable
internal data class SieveScriptGetResponse(
    val accountId: String = "",
    val state: String = "",
    val list: List<SieveScriptDto> = emptyList(),
    val notFound: List<String> = emptyList(),
)

internal data object SieveScriptGetMethod :
    JmapMethod<SieveScriptGetArgs, SieveScriptGetResponse> {
    override val name: String = "SieveScript/get"
    override val capability: String = JmapCapabilities.SIEVE
    override val argumentsSerializer = SieveScriptGetArgs.serializer()
    override val responseSerializer = SieveScriptGetResponse.serializer()
}

@Serializable
internal data class SieveScriptSetArgs(
    val accountId: String,
    val create: Map<String, JsonObject>? = null,
    val update: Map<String, JsonObject>? = null,
    val destroy: List<String>? = null,
    val onSuccessActivateScript: String? = null,
    val onSuccessDeactivateScript: Boolean? = null,
)

@Serializable
internal data class SieveScriptSetResponse(
    val accountId: String = "",
    val oldState: String = "",
    val newState: String = "",
    val created: Map<String, JsonObject> = emptyMap(),
    val updated: Map<String, JsonObject?> = emptyMap(),
    val destroyed: List<String> = emptyList(),
    val notCreated: Map<String, JsonObject> = emptyMap(),
    val notUpdated: Map<String, JsonObject> = emptyMap(),
    val notDestroyed: Map<String, JsonObject> = emptyMap(),
)

internal data object SieveScriptSetMethod :
    JmapMethod<SieveScriptSetArgs, SieveScriptSetResponse> {
    override val name: String = "SieveScript/set"
    override val capability: String = JmapCapabilities.SIEVE
    override val argumentsSerializer = SieveScriptSetArgs.serializer()
    override val responseSerializer = SieveScriptSetResponse.serializer()
}

@Serializable
internal data class SieveScriptValidateArgs(val accountId: String, val blobId: String)

@Serializable
internal data class SieveScriptValidateResponse(val error: JsonObject? = null)

internal data object SieveScriptValidateMethod :
    JmapMethod<SieveScriptValidateArgs, SieveScriptValidateResponse> {
    override val name: String = "SieveScript/validate"
    override val capability: String = JmapCapabilities.SIEVE
    override val argumentsSerializer = SieveScriptValidateArgs.serializer()
    override val responseSerializer = SieveScriptValidateResponse.serializer()
}

@Serializable
internal data class VacationResponseGetArgs(val accountId: String, val ids: List<String>)

@Serializable
internal data class VacationResponseGetResponse(
    val accountId: String = "",
    val state: String = "",
    val list: List<VacationResponseDto> = emptyList(),
)

internal data object VacationResponseGetMethod :
    JmapMethod<VacationResponseGetArgs, VacationResponseGetResponse> {
    override val name: String = "VacationResponse/get"
    override val capability: String = JmapCapabilities.VACATION_RESPONSE
    override val argumentsSerializer = VacationResponseGetArgs.serializer()
    override val responseSerializer = VacationResponseGetResponse.serializer()
}

@Serializable
internal data class VacationResponseSetArgs(
    val accountId: String,
    val update: Map<String, JsonObject>,
)

@Serializable
internal data class VacationResponseSetResponse(
    val updated: Map<String, JsonObject?> = emptyMap(),
    val notUpdated: Map<String, JsonObject> = emptyMap(),
)

internal data object VacationResponseSetMethod :
    JmapMethod<VacationResponseSetArgs, VacationResponseSetResponse> {
    override val name: String = "VacationResponse/set"
    override val capability: String = JmapCapabilities.VACATION_RESPONSE
    override val argumentsSerializer = VacationResponseSetArgs.serializer()
    override val responseSerializer = VacationResponseSetResponse.serializer()
}

internal const val VACATION_SINGLETON_ID = "singleton"
