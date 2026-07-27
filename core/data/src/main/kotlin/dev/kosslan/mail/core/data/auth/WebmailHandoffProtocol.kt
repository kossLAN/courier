package dev.kosslan.mail.core.data.auth

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.common.Clock
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Successful credential material returned by the webmail handoff. */
public sealed interface WebmailHandoffResult {
    /** Password credentials returned after the normal webmail login flow. */
    public data class Password(
        public val serverUrl: String,
        public val username: String,
        public val password: String,
    ) : WebmailHandoffResult

    /** OAuth tokens returned after the webmail's authorization flow. */
    public data class OAuth(
        public val serverUrl: String,
        public val tokens: OAuthCredentialBundle,
    ) : WebmailHandoffResult
}

/**
 * Builds and validates the fragment-based webmail authentication handoff.
 *
 * Passwords and tokens are carried in the redirect fragment so browsers do
 * not send them to either application's HTTP server access logs.
 */
public class WebmailHandoffProtocol(private val clock: Clock = Clock.System) {
    /** Creates the login URL for a cryptographically random, single-use [state]. */
    public fun buildLoginUrl(webmailUrl: String, state: String): String {
        require(state.isNotBlank()) { "OAuth handoff state must not be blank" }
        val base =
            webmailUrl
                .trimEnd('/')
                .toHttpUrlOrNull()
                ?: throw IllegalArgumentException("Webmail URL must be HTTP or HTTPS")
        return base
            .newBuilder()
            .addPathSegment(LOGIN_PATH)
            .addQueryParameter(MOBILE_REDIRECT_URI, HANDOFF_REDIRECT_URI)
            .addQueryParameter(MOBILE_STATE, state)
            .build()
            .toString()
    }

    /** Validates [expectedState] and maps the callback fragment to credentials. */
    public fun parseCallback(
        callbackUrl: String,
        expectedState: String,
    ): AppResult<WebmailHandoffResult> {
        val uri = runCatching { URI(callbackUrl) }.getOrNull()
        return if (uri != null && callbackUrl.length <= MAX_CALLBACK_LENGTH &&
            uri.isRecognizedCallback()
        ) {
            parseCallbackFragment(uri.rawFragment.orEmpty(), expectedState)
        } else {
            AppResult.Failure(AppError.Protocol())
        }
    }

    private fun parseCallbackFragment(
        rawFragment: String,
        expectedState: String,
    ): AppResult<WebmailHandoffResult> {
        val parameters = parseForm(rawFragment) ?: return AppResult.Failure(AppError.Protocol())
        val error = parameters[ERROR]
        val serverUrl = parameters[SERVER_URL]
        return when {
            error != null -> AppResult.Failure(AppError.Authentication(error))
            parameters[STATE] != expectedState -> AppResult.Failure(AppError.Authentication())
            serverUrl == null -> AppResult.Failure(AppError.Protocol())
            parameters[FLOW] == PASSWORD_FLOW -> passwordResult(serverUrl, parameters)
            parameters[FLOW] == OAUTH_FLOW -> oauthResult(serverUrl, parameters)
            else -> AppResult.Failure(AppError.Protocol())
        }
    }

    private fun passwordResult(
        serverUrl: String,
        parameters: Map<String, String>,
    ): AppResult<WebmailHandoffResult> {
        val username = parameters[USERNAME]
        val password = parameters[PASSWORD]
        return if (username != null && password != null) {
            AppResult.Success(WebmailHandoffResult.Password(serverUrl, username, password))
        } else {
            AppResult.Failure(AppError.Protocol())
        }
    }

    private fun oauthResult(
        serverUrl: String,
        parameters: Map<String, String>,
    ): AppResult<WebmailHandoffResult> {
        val accessToken = parameters[ACCESS_TOKEN]
        val tokenEndpoint = parameters[TOKEN_ENDPOINT]
        val clientId = parameters[CLIENT_ID]
        val expiresAt =
            parameters[EXPIRES_IN]
                ?.toLongOrNull()
                ?.let { clock.nowEpochMillis() + (it * MILLIS_PER_SECOND) }
        return if (accessToken != null && tokenEndpoint != null && clientId != null) {
            AppResult.Success(
                WebmailHandoffResult.OAuth(
                    serverUrl = serverUrl,
                    tokens =
                        OAuthCredentialBundle(
                            accessToken = accessToken,
                            refreshToken = parameters[REFRESH_TOKEN],
                            expiresAtEpochMillis = expiresAt,
                            tokenEndpoint = tokenEndpoint,
                            clientId = clientId,
                        ),
                ),
            )
        } else {
            AppResult.Failure(AppError.Protocol())
        }
    }
}

/** Returns whether [callbackUrl] has the exact authority and path of a supported handoff URI. */
public fun isRecognizedHandoffCallback(callbackUrl: String): Boolean =
    callbackUrl.length <= MAX_CALLBACK_LENGTH &&
        runCatching { URI(callbackUrl) }
            .getOrNull()
            ?.isRecognizedCallback() == true

private fun URI.isRecognizedCallback(): Boolean = rawUserInfo == null &&
    port == NO_PORT &&
    rawQuery == null &&
    (
        (
            scheme.equals(CALLBACK_SCHEME, ignoreCase = true) &&
                host.equals(CALLBACK_HOST, ignoreCase = true) &&
                path.orEmpty().isEmpty()
            ) ||
            (
                scheme.equals(WEBMAIL_CALLBACK_SCHEME, ignoreCase = true) &&
                    host.equals(WEBMAIL_CALLBACK_HOST, ignoreCase = true) &&
                    path == WEBMAIL_CALLBACK_PATH
                )
        )

/** Login intent encoded by a QR code distributed by a Stalwart administrator. */
public sealed interface QrLoginPayload {
    /** Opens the normal webmail handoff at [webmailUrl]. */
    public data class Connect(public val webmailUrl: String) : QrLoginPayload

    /** Redeems one short-lived, single-use pairing [code]. */
    public data class Pair(public val webmailUrl: String, public val code: String) : QrLoginPayload
}

/** Parser for the QR payload shapes defined by the RN behavioral reference. */
public object QrLoginParser {
    /** Returns a safe login payload, or `null` for unrecognized input. */
    public fun parse(raw: String): QrLoginPayload? {
        val trimmed = raw.trim()
        val uri = runCatching { URI(trimmed) }.getOrNull()
        return when {
            uri == null -> null
            uri.scheme.equals(QR_SCHEME, ignoreCase = true) -> parseCustomPayload(uri)
            else -> trimmed.takeIf(::isHttpUrl)?.let(QrLoginPayload::Connect)
        }
    }

    private fun parseCustomPayload(uri: URI): QrLoginPayload? {
        val kind = uri.host?.lowercase()
        val parameters = parseForm(uri.rawQuery.orEmpty()) ?: return null
        val server = parameters[QR_SERVER]?.takeIf(::isHttpUrl)
        return when {
            kind == null || server == null -> null

            kind == QR_CONNECT -> QrLoginPayload.Connect(server)

            kind == QR_PAIR -> parameters[QR_CODE]?.takeIf(String::isNotBlank)?.let {
                QrLoginPayload.Pair(server, it)
            }

            else -> null
        }
    }
}

private fun parseForm(raw: String): Map<String, String>? {
    val decoded =
        raw
            .split('&')
            .filter(String::isNotBlank)
            .map { part ->
                part.substringBefore('=').formDecode() to
                    part.substringAfter('=', "").formDecode()
            }
    if (decoded.any { (key, value) -> key == null || value == null }) {
        return null
    }
    return buildMap {
        decoded.forEach { (key, value) ->
            put(checkNotNull(key), checkNotNull(value))
        }
    }
}

private fun String.formDecode(): String? = runCatching {
    URLDecoder.decode(this, StandardCharsets.UTF_8.name())
}.getOrNull()

private fun isHttpUrl(value: String): Boolean {
    val url = value.toHttpUrlOrNull() ?: return false
    return url.scheme == HTTP_SCHEME || url.scheme == HTTPS_SCHEME
}

/**
 * Callback URI accepted by the current Courier webmail mobile-handoff allowlist.
 *
 * The rewritten app also accepts its package-scoped `dev.kosslan.mail://oauth`
 * callback, but the webmail and RN behavioral reference currently require this
 * compatibility URI when initiating the handoff.
 */
public const val HANDOFF_REDIRECT_URI: String = "couriermobile://auth/callback"

private const val CALLBACK_SCHEME: String = "dev.kosslan.mail"
private const val CALLBACK_HOST: String = "oauth"
private const val WEBMAIL_CALLBACK_SCHEME: String = "couriermobile"
private const val WEBMAIL_CALLBACK_HOST: String = "auth"
private const val WEBMAIL_CALLBACK_PATH: String = "/callback"
private const val LOGIN_PATH: String = "login"
private const val MOBILE_REDIRECT_URI: String = "mobile_redirect_uri"
private const val MOBILE_STATE: String = "mobile_state"
private const val ERROR: String = "error"
private const val STATE: String = "state"
private const val FLOW: String = "flow"
private const val SERVER_URL: String = "server_url"
private const val USERNAME: String = "username"
private const val PASSWORD: String = "password"
private const val ACCESS_TOKEN: String = "access_token"
private const val REFRESH_TOKEN: String = "refresh_token"
private const val EXPIRES_IN: String = "expires_in"
private const val TOKEN_ENDPOINT: String = "token_endpoint"
private const val CLIENT_ID: String = "client_id"
private const val PASSWORD_FLOW: String = "password"
private const val OAUTH_FLOW: String = "oauth"
private const val QR_SCHEME: String = "couriermail"
private const val QR_CONNECT: String = "connect"
private const val QR_PAIR: String = "pair"
private const val QR_SERVER: String = "server"
private const val QR_CODE: String = "code"
private const val HTTP_SCHEME: String = "http"
private const val HTTPS_SCHEME: String = "https"
private const val MILLIS_PER_SECOND: Long = 1_000L
private const val MAX_CALLBACK_LENGTH: Int = 64 * 1024
private const val NO_PORT: Int = -1
