package dev.kosslan.mail.core.data.push

import dev.kosslan.mail.core.common.Clock
import dev.kosslan.mail.core.jmap.NetworkException
import java.io.IOException
import kotlinx.coroutines.delay as coroutineDelay
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

internal class DefaultPushRelay(
    private val httpClient: OkHttpClient,
    private val clock: Clock,
    private val delay: suspend (Long) -> Unit = { coroutineDelay(it) },
) : PushRelay {
    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    override suspend fun register(
        relayBaseUrl: String,
        deviceClientId: String,
        fcmToken: String,
        accountLabel: String,
    ) {
        val body =
            json
                .encodeToString(
                    RelayRegistration(deviceClientId, fcmToken, accountLabel),
                ).toRequestBody(JSON_MEDIA_TYPE)
        val request =
            Request
                .Builder()
                .url(relayBaseUrl.relayUrl("api", "push", "register"))
                .post(body)
                .build()
        httpClient.executeRelay(request, "Push relay registration")
    }

    override suspend fun activity(relayBaseUrl: String, deviceClientId: String): RelayActivity {
        val request =
            Request
                .Builder()
                .url(relayBaseUrl.relayUrl("api", "push", "active", deviceClientId))
                .get()
                .build()
        return try {
            httpClient.newCall(request).execute().use(::readActivity)
        } catch (_: IOException) {
            RelayActivity.UNKNOWN
        } catch (_: SerializationException) {
            RelayActivity.UNKNOWN
        } catch (_: IllegalArgumentException) {
            RelayActivity.UNKNOWN
        }
    }

    private fun readActivity(response: Response): RelayActivity {
        if (!response.isSuccessful) {
            return RelayActivity.UNKNOWN
        }
        return when (
            json.decodeFromString<RelayActivityResponse>(response.body.string()).active
        ) {
            true -> RelayActivity.ACTIVE
            false -> RelayActivity.INACTIVE
            null -> RelayActivity.UNKNOWN
        }
    }

    override suspend fun awaitVerificationCode(
        relayBaseUrl: String,
        deviceClientId: String,
    ): String {
        val timeoutAt = clock.nowEpochMillis() + VERIFICATION_TIMEOUT_MILLIS
        var delayMillis = INITIAL_POLL_DELAY_MILLIS
        while (clock.nowEpochMillis() < timeoutAt) {
            val verificationCode = pollVerificationCode(relayBaseUrl, deviceClientId)
            if (verificationCode != null) {
                return verificationCode
            }
            delay(delayMillis)
            delayMillis = (delayMillis * POLL_DELAY_MULTIPLIER).toLong().coerceAtMost(
                MAX_POLL_DELAY_MILLIS,
            )
        }
        throw NetworkException("Timed out waiting for PushVerification from JMAP server")
    }

    override suspend fun deregister(relayBaseUrl: String, deviceClientId: String) {
        val request =
            Request
                .Builder()
                .url(relayBaseUrl.relayUrl("api", "push", "register", deviceClientId))
                .delete()
                .build()
        httpClient.executeRelay(request, "Push relay deregistration")
    }

    private fun pollVerificationCode(relayBaseUrl: String, deviceClientId: String): String? {
        val request =
            Request
                .Builder()
                .url(relayBaseUrl.relayUrl("api", "push", "verify", deviceClientId))
                .get()
                .build()
        return try {
            httpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    json
                        .decodeFromString<RelayVerificationResponse>(response.body.string())
                        .verificationCode
                        ?.takeIf(String::isNotBlank)
                } else {
                    null
                }
            }
        } catch (_: IOException) {
            null
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}

private fun String.relayUrl(vararg pathSegments: String): HttpUrl {
    val builder = toHttpUrl().newBuilder()
    pathSegments.forEach(builder::addPathSegment)
    return builder.build()
}

private fun OkHttpClient.executeRelay(request: Request, operation: String) {
    try {
        newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw NetworkException("$operation failed: ${response.code}")
            }
        }
    } catch (error: IOException) {
        throw NetworkException("$operation failed", error)
    }
}

@Serializable
private data class RelayRegistration(
    val subscriptionId: String,
    val fcmToken: String,
    val accountLabel: String,
)

@Serializable
private data class RelayActivityResponse(val active: Boolean? = null)

@Serializable
private data class RelayVerificationResponse(val verificationCode: String? = null)

private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
private const val VERIFICATION_TIMEOUT_MILLIS = 75_000L
private const val INITIAL_POLL_DELAY_MILLIS = 400L
private const val MAX_POLL_DELAY_MILLIS = 2_000L
private const val POLL_DELAY_MULTIPLIER = 1.5
