package dev.kosslan.mail.core.jmap

import kotlinx.serialization.Serializable

/**
 * OAuth token material associated with one account.
 *
 * @property accessToken current bearer access token
 * @property refreshToken token used to obtain a replacement access token
 * @property expiresAtEpochMillis access-token expiry as Unix epoch milliseconds
 * @property tokenEndpoint authorization server token endpoint, when refreshable
 * @property clientId OAuth client identifier, when refreshable
 */
@Serializable
public data class OAuthTokens(
    public val accessToken: String,
    public val refreshToken: String? = null,
    public val expiresAtEpochMillis: Long? = null,
    public val tokenEndpoint: String? = null,
    public val clientId: String? = null,
) {
    init {
        require(refreshToken == null || !tokenEndpoint.isNullOrBlank()) {
            "A refreshable token requires a token endpoint"
        }
        require(refreshToken == null || !clientId.isNullOrBlank()) {
            "A refreshable token requires a client id"
        }
    }
}
