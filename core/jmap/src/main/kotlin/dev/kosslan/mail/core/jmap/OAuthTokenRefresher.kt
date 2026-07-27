package dev.kosslan.mail.core.jmap

import dev.kosslan.mail.core.common.Clock
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Exchanges OAuth refresh tokens with single-flight request deduplication.
 *
 * This ports the behavior of `src/lib/oauth.ts` from the RN reference: all
 * concurrent callers using the same refresh token share one HTTP exchange,
 * including its success or failure, while later calls start a new exchange.
 */
public class OAuthTokenRefresher(
    private val httpClient: OkHttpClient,
    private val clock: Clock = Clock.System,
    private val json: Json = JmapJson.default,
) {
    private val activeRefreshes: MutableMap<String, CompletableDeferred<OAuthTokens>> =
        mutableMapOf()
    private val activeRefreshesMutex: Mutex = Mutex()

    /** Returns a refreshed token bundle, preserving an unrotated refresh token. */
    public suspend fun refresh(tokens: OAuthTokens): OAuthTokens {
        val refreshToken =
            tokens.refreshToken
                ?: throw AuthenticationException("No refresh token available")
        val (result, ownsRefresh) = acquireRefresh(refreshToken)

        if (ownsRefresh) {
            completeRefresh(result, tokens, refreshToken)
        }
        return result.await()
    }

    private suspend fun acquireRefresh(
        refreshToken: String,
    ): Pair<CompletableDeferred<OAuthTokens>, Boolean> = activeRefreshesMutex.withLock {
        val active = activeRefreshes[refreshToken]
        if (active != null) {
            active to false
        } else {
            CompletableDeferred<OAuthTokens>().also {
                activeRefreshes[refreshToken] = it
            } to true
        }
    }

    private suspend fun completeRefresh(
        result: CompletableDeferred<OAuthTokens>,
        tokens: OAuthTokens,
        refreshToken: String,
    ) {
        val outcome = runCatching { exchange(tokens, refreshToken) }
        outcome.fold(result::complete, result::completeExceptionally)
        activeRefreshesMutex.withLock {
            if (activeRefreshes[refreshToken] === result) {
                activeRefreshes.remove(refreshToken)
            }
        }
    }

    private suspend fun exchange(tokens: OAuthTokens, refreshToken: String): OAuthTokens {
        val tokenEndpoint = tokens.requireTokenEndpoint()
        val clientId = tokens.requireClientId()
        val request =
            Request
                .Builder()
                .url(tokenEndpoint)
                .header(ACCEPT, JSON_MEDIA_TYPE_VALUE)
                .post(
                    FormBody
                        .Builder()
                        .add(GRANT_TYPE, REFRESH_TOKEN_GRANT)
                        .add(REFRESH_TOKEN, refreshToken)
                        .add(CLIENT_ID, clientId)
                        .build(),
                ).build()
        return executeTokenRequest(request).use {
            decodeRefreshResponse(it, tokens, refreshToken)
        }
    }

    private suspend fun executeTokenRequest(request: Request) = try {
        httpClient.newCall(request).await()
    } catch (error: IOException) {
        throw NetworkException("OAuth token refresh failed", error)
    }

    private fun decodeRefreshResponse(
        response: okhttp3.Response,
        tokens: OAuthTokens,
        refreshToken: String,
    ): OAuthTokens {
        if (!response.isSuccessful) {
            throw AuthenticationException("Token refresh failed: ${response.code}")
        }
        val body = response.body.string()
        val decoded =
            try {
                json.decodeFromString(OAuthRefreshResponse.serializer(), body)
            } catch (error: SerializationException) {
                throw ProtocolException("Could not decode OAuth token refresh response", error)
            }
        return decoded.toTokens(tokens, refreshToken, clock.nowEpochMillis())
    }
}

@Serializable
private data class OAuthRefreshResponse(
    @SerialName("access_token")
    val accessToken: String? = null,
    @SerialName("refresh_token")
    val refreshToken: String? = null,
    @SerialName("expires_in")
    val expiresInSeconds: Long? = null,
) {
    fun toTokens(
        previous: OAuthTokens,
        previousRefreshToken: String,
        nowEpochMillis: Long,
    ): OAuthTokens = OAuthTokens(
        accessToken =
            accessToken
                ?: throw AuthenticationException(
                    "Token refresh response missing access_token",
                ),
        refreshToken = refreshToken ?: previousRefreshToken,
        expiresAtEpochMillis =
            expiresInSeconds?.let { nowEpochMillis + (it * MILLIS_PER_SECOND) },
        tokenEndpoint = previous.tokenEndpoint,
        clientId = previous.clientId,
    )
}

private const val ACCEPT: String = "Accept"
private const val JSON_MEDIA_TYPE_VALUE: String = "application/json"
private const val GRANT_TYPE: String = "grant_type"
private const val REFRESH_TOKEN_GRANT: String = "refresh_token"
private const val REFRESH_TOKEN: String = "refresh_token"
private const val CLIENT_ID: String = "client_id"
private const val MILLIS_PER_SECOND: Long = 1_000L

private fun OAuthTokens.requireTokenEndpoint(): String = tokenEndpoint
    ?: throw AuthenticationException("Refreshable OAuth tokens require a token endpoint")

private fun OAuthTokens.requireClientId(): String = clientId
    ?: throw AuthenticationException("Refreshable OAuth tokens require a client id")
