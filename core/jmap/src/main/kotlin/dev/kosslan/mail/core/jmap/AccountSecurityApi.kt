package dev.kosslan.mail.core.jmap

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/** Server-side encryption mode reported by Stalwart account settings. */
public enum class EncryptionAtRest {
    /** Stored messages are not encrypted by Stalwart. */
    DISABLED,

    /** Stored messages use AES-128 encryption. */
    AES_128,

    /** Stored messages use AES-256 encryption. */
    AES_256,
}

/** Kind of revocable Stalwart account credential. */
public enum class AccountCredentialKind {
    /** Password for a mail client or other user-facing protocol client. */
    APP_PASSWORD,

    /** Key for scripts and Stalwart management JMAP operations. */
    API_KEY,
}

/** Existing Stalwart application password or API key metadata. */
public data class AccountCredentialInfo(
    public val id: String,
    public val description: String,
    public val createdAt: String?,
    public val expiresAt: String?,
    public val allowedIps: List<String>,
)

/** User-supplied fields for a new Stalwart credential. */
public data class AccountCredentialInput(
    public val description: String,
    public val expiresAt: String? = null,
    public val allowedIps: List<String> = emptyList(),
)

/** Secret returned once when Stalwart creates a credential. */
public data class CreatedAccountCredential(public val id: String, public val secret: String)

/** Capability-gated account-security state exposed by Stalwart. */
public data class AccountSecurityOverview(
    public val otpEnabled: Boolean,
    public val appPasswords: List<AccountCredentialInfo>,
    public val apiKeys: List<AccountCredentialInfo>,
    public val displayName: String,
    public val encryptionAtRest: EncryptionAtRest,
)

/** Typed access to Stalwart's `urn:stalwart:jmap` account-security methods. */
@Suppress("TooManyFunctions") // The API deliberately keeps one cohesive security boundary.
public class AccountSecurityApi(private val client: JmapClient) {
    /** Whether the connected session advertises Stalwart's extension capability. */
    public val isSupported: Boolean
        get() = client.hasCapability(JmapCapabilities.STALWART)

    /** Stalwart management account, falling back to the primary mail account. */
    public val accountId: String
        get() =
            client.currentSession
                ?.primaryAccounts
                ?.get(JmapCapabilities.STALWART)
                ?: client.accountId

    /** Loads password, TOTP, credential, display-name, and encryption state. */
    public suspend fun getOverview(): AccountSecurityOverview {
        requireSupported()
        val initialBuilder = JmapRequestBuilder()
        val passwordCall =
            initialBuilder.call(
                AccountPasswordGetMethod,
                StalwartGetArgs(accountId, listOf(ACCOUNT_SECURITY_SINGLETON_ID)),
            )
        val appQueryCall =
            initialBuilder.call(AppPasswordQueryMethod, CredentialQueryArgs(accountId))
        val apiQueryCall =
            initialBuilder.call(ApiKeyQueryMethod, CredentialQueryArgs(accountId))
        val settingsCall =
            initialBuilder.call(
                AccountSettingsGetMethod,
                StalwartGetArgs(accountId, listOf(ACCOUNT_SECURITY_SINGLETON_ID)),
            )
        val initial = client.execute(initialBuilder.build())
        val password = initial[passwordCall].list.firstOrNull()
        val appIds = initial[appQueryCall].ids
        val apiIds = initial[apiQueryCall].ids
        val settings = initial[settingsCall].list.firstOrNull()
        val credentials = getCredentials(appIds, apiIds)
        return AccountSecurityOverview(
            otpEnabled = password?.otpAuth?.string("otpUrl").isNullOrBlank().not(),
            appPasswords = credentials.first,
            apiKeys = credentials.second,
            displayName = settings?.description.orEmpty(),
            encryptionAtRest = settings?.encryptionAtRest.toEncryptionAtRest(),
        )
    }

    /** Changes the account password after verifying [currentPassword]. */
    public suspend fun changePassword(currentPassword: String, newPassword: String) {
        updatePassword(
            buildJsonObject {
                put("currentSecret", JsonPrimitive(currentPassword))
                put("secret", JsonPrimitive(newPassword))
            },
        )
    }

    /** Enables TOTP after Stalwart verifies [code] against [otpUrl]. */
    public suspend fun enableTotp(currentPassword: String, otpUrl: String, code: String) {
        updatePassword(
            buildJsonObject {
                put("currentSecret", JsonPrimitive(currentPassword))
                put(
                    "otpAuth",
                    buildJsonObject {
                        put("otpUrl", JsonPrimitive(otpUrl))
                        put("otpCode", JsonPrimitive(code))
                    },
                )
            },
        )
    }

    /** Disables TOTP after verifying [currentPassword]. */
    public suspend fun disableTotp(currentPassword: String) {
        updatePassword(
            buildJsonObject {
                put("currentSecret", JsonPrimitive(currentPassword))
                put(
                    "otpAuth",
                    buildJsonObject {
                        put("otpUrl", JsonNull)
                    },
                )
            },
        )
    }

    /** Updates the account display name stored in Stalwart account settings. */
    public suspend fun updateDisplayName(displayName: String) {
        val response =
            client.request {
                call(
                    AccountSettingsSetMethod,
                    StalwartSetArgs(
                        accountId = accountId,
                        update =
                            mapOf(
                                ACCOUNT_SECURITY_SINGLETON_ID to
                                    buildJsonObject {
                                        put(
                                            "description",
                                            displayName
                                                .takeIf(String::isNotBlank)
                                                ?.let(::JsonPrimitive)
                                                ?: JsonNull,
                                        )
                                    },
                            ),
                    ),
                )
            }
        response.raiseUpdateError(ACCOUNT_SECURITY_SINGLETON_ID)
    }

    /** Creates one application password or API key and returns its one-time secret. */
    public suspend fun createCredential(
        kind: AccountCredentialKind,
        input: AccountCredentialInput,
    ): CreatedAccountCredential {
        requireSupported()
        val response =
            client.request {
                call(
                    kind.setMethod,
                    StalwartSetArgs(
                        accountId = accountId,
                        create = mapOf(NEW_ACCOUNT_CREDENTIAL_ID to input.toPatch()),
                    ),
                )
            }
        response.notCreated[NEW_ACCOUNT_CREDENTIAL_ID]?.raiseAccountSecurityError()
        val created =
            response.created[NEW_ACCOUNT_CREDENTIAL_ID]
                ?: throw ProtocolException("Stalwart omitted the created credential")
        return created.toCreatedCredential()
    }

    /** Permanently revokes an application password or API key. */
    public suspend fun removeCredential(kind: AccountCredentialKind, credentialId: String) {
        requireSupported()
        val response =
            client.request {
                call(
                    kind.setMethod,
                    StalwartSetArgs(accountId = accountId, destroy = listOf(credentialId)),
                )
            }
        response.notDestroyed[credentialId]?.raiseAccountSecurityError()
    }

    private suspend fun getCredentials(
        appIds: List<String>,
        apiIds: List<String>,
    ): Pair<List<AccountCredentialInfo>, List<AccountCredentialInfo>> {
        if (appIds.isEmpty() &&
            apiIds.isEmpty()
        ) {
            return emptyList<AccountCredentialInfo>() to emptyList()
        }
        val builder = JmapRequestBuilder()
        val appCall =
            appIds
                .takeIf(List<String>::isNotEmpty)
                ?.let { builder.call(AppPasswordGetMethod, StalwartGetArgs(accountId, it)) }
        val apiCall =
            apiIds
                .takeIf(List<String>::isNotEmpty)
                ?.let { builder.call(ApiKeyGetMethod, StalwartGetArgs(accountId, it)) }
        val response = client.execute(builder.build())
        return appCall
            ?.let { response[it].list.map(AccountCredentialWireDto::toDomain) }
            .orEmpty() to
            apiCall
                ?.let { response[it].list.map(AccountCredentialWireDto::toDomain) }
                .orEmpty()
    }

    private suspend fun updatePassword(patch: JsonObject) {
        requireSupported()
        val response =
            client.request {
                call(
                    AccountPasswordSetMethod,
                    StalwartSetArgs(
                        accountId = accountId,
                        update = mapOf(ACCOUNT_SECURITY_SINGLETON_ID to patch),
                    ),
                )
            }
        response.raiseUpdateError(ACCOUNT_SECURITY_SINGLETON_ID)
    }

    private fun requireSupported() {
        if (!isSupported) {
            throw UnsupportedOperationException("Stalwart account security is unavailable")
        }
    }
}

private val AccountCredentialKind.setMethod:
    JmapMethod<StalwartSetArgs, StalwartSetResponse>
    get() =
        when (this) {
            AccountCredentialKind.APP_PASSWORD -> AppPasswordSetMethod
            AccountCredentialKind.API_KEY -> ApiKeySetMethod
        }

internal val AccountCredentialKind.wireType: String
    get() =
        when (this) {
            AccountCredentialKind.APP_PASSWORD -> "AppPassword"
            AccountCredentialKind.API_KEY -> "ApiKey"
        }

internal val AccountCredentialKind.setMethodName: String
    get() = "x:$wireType/set"

private fun AccountCredentialInput.toPatch(): JsonObject = buildJsonObject {
    put("description", JsonPrimitive(description))
    expiresAt?.let { put("expiresAt", JsonPrimitive(it)) }
    if (allowedIps.isNotEmpty()) {
        put(
            "allowedIps",
            buildJsonObject {
                allowedIps.forEach { put(it, JsonPrimitive(true)) }
            },
        )
    }
}

private fun AccountCredentialWireDto.toDomain(): AccountCredentialInfo = AccountCredentialInfo(
    id = id,
    description = description,
    createdAt = createdAt,
    expiresAt = expiresAt,
    allowedIps =
        when (val ips = allowedIps) {
            is JsonObject -> ips.keys.toList()
            is JsonArray -> ips.mapNotNull { it.jsonPrimitive.contentOrNull }
            else -> emptyList()
        },
)

private fun StalwartSetResponse.raiseUpdateError(id: String) {
    notUpdated[id]?.raiseAccountSecurityError()
}

private fun JsonObject.toCreatedCredential(): CreatedAccountCredential {
    val id = string("id")
    val secret = string("secret")
    if (id == null || secret == null) {
        throw ProtocolException("Stalwart omitted the created credential id or secret")
    }
    return CreatedAccountCredential(id, secret)
}

private fun JsonObject.raiseAccountSecurityError(): Nothing = throw MethodErrorException(
    type = string("type") ?: "serverFail",
    description = string("description"),
    properties = this,
)

private fun JsonObject?.toEncryptionAtRest(): EncryptionAtRest = when (this?.string("@type")) {
    "Aes128" -> EncryptionAtRest.AES_128
    "Aes256" -> EncryptionAtRest.AES_256
    else -> EncryptionAtRest.DISABLED
}

private fun JsonObject.string(name: String): String? = get(name)
    ?.jsonPrimitive
    ?.contentOrNull
