package dev.kosslan.mail.core.data.auth

import dev.kosslan.mail.core.jmap.Credentials
import dev.kosslan.mail.core.jmap.OAuthTokens
import java.net.URI
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Complete private connection material for one signed-in account.
 *
 * @property accountId stable `username@host` local identifier
 * @property serverUrl normalized public origin of the Stalwart server
 * @property username login name and account label
 * @property authentication password or bearer authentication material
 * @property clientCertificateAlias optional Android KeyChain alias for mTLS
 */
@Serializable
public data class AccountCredentials(
    public val accountId: String,
    public val serverUrl: String,
    public val username: String,
    public val authentication: AccountAuthentication,
    public val clientCertificateAlias: String? = null,
) {
    public companion object {
        /** Creates credentials with a normalized URL and derived account id. */
        public fun create(
            serverUrl: String,
            username: String,
            authentication: AccountAuthentication,
            clientCertificateAlias: String? = null,
        ): AccountCredentials {
            val normalizedUrl = normalizeServerUrl(serverUrl)
            return AccountCredentials(
                accountId = AccountId.create(username, normalizedUrl),
                serverUrl = normalizedUrl,
                username = username,
                authentication = authentication,
                clientCertificateAlias = clientCertificateAlias,
            )
        }
    }
}

/** Authentication variants persisted by [CredentialStore]. */
@Serializable
public sealed interface AccountAuthentication {
    /** Password used with HTTP Basic authentication. */
    @Serializable
    @SerialName("password")
    public data class Password(public val password: String) : AccountAuthentication

    /** Bearer bundle used for OAuth or a static access token. */
    @Serializable
    @SerialName("bearer")
    public data class Bearer(public val tokens: OAuthCredentialBundle) : AccountAuthentication
}

/**
 * Storage-facing OAuth token bundle that does not expose JMAP module types.
 *
 * @property accessToken current bearer access token
 * @property refreshToken optional refresh token
 * @property expiresAtEpochMillis access-token expiry
 * @property tokenEndpoint authorization server token endpoint
 * @property clientId OAuth client identifier
 */
@Serializable
public data class OAuthCredentialBundle(
    public val accessToken: String,
    public val refreshToken: String? = null,
    public val expiresAtEpochMillis: Long? = null,
    public val tokenEndpoint: String? = null,
    public val clientId: String? = null,
)

/** Stable local account-id generation matching the RN behavioral reference. */
public object AccountId {
    /** Returns `username@host`, preserving path-prefix-free host identity. */
    public fun create(username: String, serverUrl: String): String {
        val host =
            runCatching { URI(serverUrl).host }
                .getOrNull()
                ?.takeIf(String::isNotBlank)
                ?.lowercase()
                ?: serverUrl
                    .replace(HTTP_SCHEME, "")
                    .substringBefore('/')
                    .lowercase()
        return "$username@$host"
    }
}

internal fun AccountCredentials.toJmapCredentials(): Credentials =
    when (val auth = authentication) {
        is AccountAuthentication.Password -> Credentials.Basic(username, auth.password)
        is AccountAuthentication.Bearer -> Credentials.Bearer(auth.tokens.toJmapTokens())
    }

internal fun OAuthCredentialBundle.toJmapTokens(): OAuthTokens = OAuthTokens(
    accessToken = accessToken,
    refreshToken = refreshToken,
    expiresAtEpochMillis = expiresAtEpochMillis,
    tokenEndpoint = tokenEndpoint,
    clientId = clientId,
)

internal fun OAuthTokens.toCredentialBundle(): OAuthCredentialBundle = OAuthCredentialBundle(
    accessToken = accessToken,
    refreshToken = refreshToken,
    expiresAtEpochMillis = expiresAtEpochMillis,
    tokenEndpoint = tokenEndpoint,
    clientId = clientId,
)

internal fun AccountCredentials.withNormalizedServerUrl(): AccountCredentials {
    val normalizedUrl = normalizeServerUrl(serverUrl)
    return if (normalizedUrl == serverUrl) this else copy(serverUrl = normalizedUrl)
}

private fun normalizeServerUrl(serverUrl: String): String {
    val trimmed = serverUrl.trim().trimEnd('/')
    return if (EXPLICIT_URL_SCHEME.containsMatchIn(trimmed)) {
        trimmed
    } else {
        "https://$trimmed"
    }
}

private val EXPLICIT_URL_SCHEME: Regex =
    Regex("^[A-Za-z][A-Za-z0-9+.-]*://")
private val HTTP_SCHEME: Regex = Regex("^https?://", RegexOption.IGNORE_CASE)
