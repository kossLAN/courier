package dev.kosslan.mail.core.data.auth

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.common.Clock
import dev.kosslan.mail.core.jmap.ClientCertificateSource
import dev.kosslan.mail.core.jmap.MtlsOkHttpClientFactory
import java.io.IOException
import java.security.GeneralSecurityException
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

/**
 * Successful redemption of a cross-device one-time pairing code.
 *
 * @property serverUrl JMAP server origin returned by the webmail
 * @property tokens OAuth token bundle minted for the Android client
 */
public data class PairingResult(
    public val serverUrl: String,
    public val tokens: OAuthCredentialBundle,
)

/** Exchanges one-time QR pairing codes for OAuth credentials. */
public interface PairingService {
    /** Redeems [code] at [webmailUrl], returning typed application errors. */
    public suspend fun redeem(
        webmailUrl: String,
        code: String,
        clientCertificateAlias: String? = null,
    ): AppResult<PairingResult>
}

/** OkHttp implementation of the webmail pairing redemption protocol. */
public class DefaultPairingService(
    private val baseHttpClient: OkHttpClient,
    private val certificateSource: ClientCertificateSource,
    private val clock: Clock = Clock.System,
    private val json: Json =
        Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        },
) : PairingService {
    override suspend fun redeem(
        webmailUrl: String,
        code: String,
        clientCertificateAlias: String?,
    ): AppResult<PairingResult> {
        val endpoint =
            webmailUrl
                .trimEnd('/')
                .toHttpUrlOrNull()
                ?.newBuilder()
                ?.addPathSegments(PAIRING_REDEMPTION_PATH)
                ?.build()
        val httpClient = clientFor(clientCertificateAlias)
        return when {
            endpoint == null -> AppResult.Failure(AppError.Protocol())
            httpClient == null -> AppResult.Failure(AppError.Authentication())
            else -> execute(httpClient, request(endpoint.toString(), code))
        }
    }

    private fun request(endpoint: String, code: String): Request {
        val body =
            json
                .encodeToString(PairingRequest(code))
                .toRequestBody(JSON_MEDIA_TYPE)
        return Request
            .Builder()
            .url(endpoint)
            .header(ACCEPT, JSON_MEDIA_TYPE_VALUE)
            .post(body)
            .build()
    }

    private fun clientFor(clientCertificateAlias: String?): OkHttpClient? = try {
        clientCertificateAlias?.let { alias ->
            MtlsOkHttpClientFactory(baseHttpClient).create(alias, certificateSource)
        } ?: baseHttpClient
    } catch (_: GeneralSecurityException) {
        null
    } catch (_: IllegalStateException) {
        null
    }

    private suspend fun execute(
        httpClient: OkHttpClient,
        request: Request,
    ): AppResult<PairingResult> {
        val response =
            try {
                httpClient.newCall(request).await()
            } catch (_: IOException) {
                return AppResult.Failure(AppError.Network())
            }
        return response.use(::decode)
    }

    private fun decode(response: Response): AppResult<PairingResult> {
        val decoded =
            try {
                json.decodeFromString<PairingResponse>(response.body.string())
            } catch (_: SerializationException) {
                null
            }
        return when {
            !response.isSuccessful -> AppResult.Failure(AppError.Authentication())

            decoded == null -> AppResult.Failure(AppError.Protocol())

            else ->
                decoded
                    .toResult(clock.nowEpochMillis())
                    ?.let { AppResult.Success(it) }
                    ?: AppResult.Failure(AppError.Protocol())
        }
    }
}

@Serializable
private data class PairingRequest(
    @SerialName("pairing_code")
    val pairingCode: String,
)

@Serializable
private data class PairingResponse(
    @SerialName("server_url")
    val serverUrl: String? = null,
    @SerialName("access_token")
    val accessToken: String? = null,
    @SerialName("refresh_token")
    val refreshToken: String? = null,
    @SerialName("expires_in")
    val expiresInSeconds: Long? = null,
    @SerialName("token_endpoint")
    val tokenEndpoint: String? = null,
    @SerialName("client_id")
    val clientId: String? = null,
) {
    fun toResult(nowEpochMillis: Long): PairingResult? {
        val hasAllFields =
            listOfNotNull(serverUrl, accessToken, tokenEndpoint, clientId).size ==
                PAIRING_REQUIRED_FIELD_COUNT
        return if (hasAllFields) {
            PairingResult(
                serverUrl = requireNotNull(serverUrl),
                tokens =
                    OAuthCredentialBundle(
                        accessToken = requireNotNull(accessToken),
                        refreshToken = refreshToken,
                        expiresAtEpochMillis =
                            expiresInSeconds?.let { nowEpochMillis + (it * MILLIS_PER_SECOND) },
                        tokenEndpoint = requireNotNull(tokenEndpoint),
                        clientId = requireNotNull(clientId),
                    ),
            )
        } else {
            null
        }
    }
}

private suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue(
        object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (continuation.isActive) {
                    continuation.resumeWithException(e)
                }
            }

            override fun onResponse(call: Call, response: Response) {
                if (continuation.isActive) {
                    continuation.resumeWith(Result.success(response))
                } else {
                    response.close()
                }
            }
        },
    )
}

private const val PAIRING_REDEMPTION_PATH: String = "api/auth/pair/redeem"
private const val ACCEPT: String = "Accept"
private const val JSON_MEDIA_TYPE_VALUE: String = "application/json"
private const val MILLIS_PER_SECOND: Long = 1_000L
private const val PAIRING_REQUIRED_FIELD_COUNT: Int = 4
private val JSON_MEDIA_TYPE = JSON_MEDIA_TYPE_VALUE.toMediaType()
