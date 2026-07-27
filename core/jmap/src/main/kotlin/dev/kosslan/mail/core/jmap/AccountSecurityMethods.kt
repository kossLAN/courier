package dev.kosslan.mail.core.jmap

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

@Serializable
internal data class StalwartGetArgs(val accountId: String, val ids: List<String>)

@Serializable
internal data class AccountPasswordGetResponse(
    val accountId: String = "",
    val list: List<AccountPasswordWireDto> = emptyList(),
)

@Serializable
internal data class AccountPasswordWireDto(
    val id: String = ACCOUNT_SECURITY_SINGLETON_ID,
    val otpAuth: JsonObject = JsonObject(emptyMap()),
)

internal data object AccountPasswordGetMethod :
    JmapMethod<StalwartGetArgs, AccountPasswordGetResponse> {
    override val name: String = "x:AccountPassword/get"
    override val capability: String = JmapCapabilities.STALWART
    override val argumentsSerializer = StalwartGetArgs.serializer()
    override val responseSerializer = AccountPasswordGetResponse.serializer()
}

@Serializable
internal data class AccountSettingsGetResponse(
    val accountId: String = "",
    val list: List<AccountSettingsWireDto> = emptyList(),
)

@Serializable
internal data class AccountSettingsWireDto(
    val id: String = ACCOUNT_SECURITY_SINGLETON_ID,
    val description: String? = null,
    val encryptionAtRest: JsonObject = JsonObject(emptyMap()),
)

internal data object AccountSettingsGetMethod :
    JmapMethod<StalwartGetArgs, AccountSettingsGetResponse> {
    override val name: String = "x:AccountSettings/get"
    override val capability: String = JmapCapabilities.STALWART
    override val argumentsSerializer = StalwartGetArgs.serializer()
    override val responseSerializer = AccountSettingsGetResponse.serializer()
}

@Serializable
internal data class CredentialQueryArgs(val accountId: String)

@Serializable
internal data class CredentialQueryResponse(
    val accountId: String = "",
    val ids: List<String> = emptyList(),
)

internal data object AppPasswordQueryMethod :
    JmapMethod<CredentialQueryArgs, CredentialQueryResponse> {
    override val name: String = "x:AppPassword/query"
    override val capability: String = JmapCapabilities.STALWART
    override val argumentsSerializer = CredentialQueryArgs.serializer()
    override val responseSerializer = CredentialQueryResponse.serializer()
}

internal data object ApiKeyQueryMethod :
    JmapMethod<CredentialQueryArgs, CredentialQueryResponse> {
    override val name: String = "x:ApiKey/query"
    override val capability: String = JmapCapabilities.STALWART
    override val argumentsSerializer = CredentialQueryArgs.serializer()
    override val responseSerializer = CredentialQueryResponse.serializer()
}

@Serializable
internal data class CredentialGetResponse(
    val accountId: String = "",
    val list: List<AccountCredentialWireDto> = emptyList(),
)

@Serializable
internal data class AccountCredentialWireDto(
    val id: String,
    val description: String = "",
    val createdAt: String? = null,
    val expiresAt: String? = null,
    val allowedIps: JsonElement? = null,
)

internal data object AppPasswordGetMethod :
    JmapMethod<StalwartGetArgs, CredentialGetResponse> {
    override val name: String = "x:AppPassword/get"
    override val capability: String = JmapCapabilities.STALWART
    override val argumentsSerializer = StalwartGetArgs.serializer()
    override val responseSerializer = CredentialGetResponse.serializer()
}

internal data object ApiKeyGetMethod :
    JmapMethod<StalwartGetArgs, CredentialGetResponse> {
    override val name: String = "x:ApiKey/get"
    override val capability: String = JmapCapabilities.STALWART
    override val argumentsSerializer = StalwartGetArgs.serializer()
    override val responseSerializer = CredentialGetResponse.serializer()
}

@Serializable
internal data class StalwartSetArgs(
    val accountId: String,
    val create: Map<String, JsonObject>? = null,
    val update: Map<String, JsonObject>? = null,
    val destroy: List<String>? = null,
)

@Serializable
internal data class StalwartSetResponse(
    val created: Map<String, JsonObject> = emptyMap(),
    val updated: Map<String, JsonObject?> = emptyMap(),
    val destroyed: List<String> = emptyList(),
    val notCreated: Map<String, JsonObject> = emptyMap(),
    val notUpdated: Map<String, JsonObject> = emptyMap(),
    val notDestroyed: Map<String, JsonObject> = emptyMap(),
)

internal data object AccountPasswordSetMethod :
    JmapMethod<StalwartSetArgs, StalwartSetResponse> {
    override val name: String = "x:AccountPassword/set"
    override val capability: String = JmapCapabilities.STALWART
    override val argumentsSerializer = StalwartSetArgs.serializer()
    override val responseSerializer = StalwartSetResponse.serializer()
}

internal data object AccountSettingsSetMethod :
    JmapMethod<StalwartSetArgs, StalwartSetResponse> {
    override val name: String = "x:AccountSettings/set"
    override val capability: String = JmapCapabilities.STALWART
    override val argumentsSerializer = StalwartSetArgs.serializer()
    override val responseSerializer = StalwartSetResponse.serializer()
}

internal data object AppPasswordSetMethod :
    JmapMethod<StalwartSetArgs, StalwartSetResponse> {
    override val name: String = "x:AppPassword/set"
    override val capability: String = JmapCapabilities.STALWART
    override val argumentsSerializer = StalwartSetArgs.serializer()
    override val responseSerializer = StalwartSetResponse.serializer()
}

internal data object ApiKeySetMethod :
    JmapMethod<StalwartSetArgs, StalwartSetResponse> {
    override val name: String = "x:ApiKey/set"
    override val capability: String = JmapCapabilities.STALWART
    override val argumentsSerializer = StalwartSetArgs.serializer()
    override val responseSerializer = StalwartSetResponse.serializer()
}

internal const val ACCOUNT_SECURITY_SINGLETON_ID = "singleton"
internal const val NEW_ACCOUNT_CREDENTIAL_ID = "new-credential"
