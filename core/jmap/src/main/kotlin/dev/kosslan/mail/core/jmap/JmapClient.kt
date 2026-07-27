package dev.kosslan.mail.core.jmap

import dev.kosslan.mail.core.common.Clock
import dev.kosslan.mail.core.jmap.stalwart.SessionUrlRewriter
import dev.kosslan.mail.core.jmap.stalwart.StalwartCapabilityResolver
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

/**
 * Per-account JMAP client for session discovery and typed method calls.
 *
 * Credentials and mutable session state are deliberately instance-local so
 * account switches never mutate a singleton used by concurrent work.
 */
public class JmapClient(
    httpClient: OkHttpClient,
    private val json: Json = JmapJson.default,
    private val clock: Clock = Clock.System,
    private val onOAuthTokensChanged: suspend (OAuthTokens) -> Unit = {},
) {
    private val baseHttpClient: OkHttpClient = httpClient
    private var authenticatedHttpClient: OkHttpClient = httpClient
    private var session: JmapSession? = null
    private var resolvedAccountId: String? = null

    /** Most recently discovered session, or `null` before connection. */
    public val currentSession: JmapSession?
        get() = session

    /** Primary mail, core, or first available account id. */
    public val accountId: String
        get() = checkNotNull(resolvedAccountId) { "Not authenticated; call connect first" }

    /** Whether this instance has a discovered session and resolved account. */
    public val isConnected: Boolean
        get() = session != null && resolvedAccountId != null

    /**
     * Discovers a JMAP session using [credentials].
     *
     * Bare hostnames default to HTTPS. Deployments with a path prefix remain
     * intact, while malformed or unsupported URLs fail as a protocol error.
     */
    public suspend fun connect(serverUrl: String, credentials: Credentials): JmapSession {
        val baseUrl = normalizeServerUrl(serverUrl)
        authenticatedHttpClient = authenticatedClient(credentials)
        val request =
            Request
                .Builder()
                .url("$baseUrl/.well-known/jmap")
                .header(ACCEPT, JSON_MEDIA_TYPE_VALUE)
                .get()
                .build()
        val discovered =
            executeHttp(request).use { response ->
                when {
                    response.code == HTTP_UNAUTHORIZED -> {
                        throw AuthenticationException("Invalid credentials")
                    }

                    !response.isSuccessful -> {
                        throw NetworkException(
                            "Session discovery failed: ${response.code} ${response.message}",
                        )
                    }
                }
                decodeSession(response)
            }
        val rewritten = SessionUrlRewriter.rewrite(discovered, baseUrl)
        val account = resolveAccountId(rewritten)
        session = rewritten
        resolvedAccountId = account
        return rewritten
    }

    /** Clears in-memory session and credential state without external writes. */
    public fun disconnect() {
        session = null
        resolvedAccountId = null
        authenticatedHttpClient = baseHttpClient
    }

    /** Returns whether the current session advertises [capability]. */
    public fun hasCapability(capability: String): Boolean {
        val activeSession = currentSession ?: return false
        return activeSession.capabilities.containsKey(capability) ||
            StalwartCapabilityResolver.accountAdvertises(
                activeSession,
                resolvedAccountId,
                capability,
            )
    }

    /**
     * Observes RFC 8620 state changes using the authenticated session event source.
     *
     * Network closures reconnect with bounded exponential backoff until the
     * collecting coroutine is cancelled. Authentication failures remain terminal.
     */
    public fun stateChanges(): Flow<StateChange> {
        val activeSession = checkNotNull(currentSession) { "Not connected" }
        return StateChangeClient(
            authenticatedHttpClient,
            json,
        ).observe(activeSession.eventSourceUrl)
    }

    /**
     * Builds one request and returns the selected call's typed response.
     *
     * The final expression in [block] chooses which response slot is returned;
     * earlier calls remain available for RFC 8620 back-references.
     */
    public suspend fun <Response> request(
        block: JmapRequestBuilder.() -> JmapCall<Response>,
    ): Response {
        val builder = JmapRequestBuilder(json)
        val selected = builder.block()
        val response = execute(builder.build())
        return response[selected]
    }

    /** Executes an already-built typed JMAP request. */
    public suspend fun execute(request: JmapRequest): JmapResponse {
        val activeSession = checkNotNull(currentSession) { "Not connected" }
        val body = requestJson(request).toString()
        val httpRequest =
            Request
                .Builder()
                .url(activeSession.apiUrl)
                .post(body.toRequestBody(JSON_MEDIA_TYPE))
                .build()
        return executeHttp(httpRequest).use { response ->
            response.throwIfUnauthorized()
            response.throwIfRateLimited()
            response.throwIfUnsuccessful()
            val responseBody = response.requireBody("JMAP response body is empty")
            decodeJmapResponse(json, request, responseBody)
        }
    }

    internal suspend fun executeHttp(request: Request): Response = try {
        authenticatedHttpClient.newCall(request).await()
    } catch (error: IOException) {
        throw NetworkException("Network request failed", error)
    }

    private fun authenticatedClient(credentials: Credentials): OkHttpClient {
        val authenticationState =
            AuthenticationState(
                initialCredentials = credentials,
                refresher = OAuthTokenRefresher(baseHttpClient, clock, json),
                clock = clock,
                onOAuthTokensChanged = onOAuthTokensChanged,
            )
        return baseHttpClient
            .newBuilder()
            .addInterceptor(AuthInterceptor(authenticationState))
            .authenticator(OAuthAuthenticator(authenticationState))
            .build()
    }

    private fun decodeSession(response: Response): JmapSession {
        val body = response.requireBody("Session discovery response body is empty")
        return try {
            json.decodeFromString(JmapSession.serializer(), body)
        } catch (error: SerializationException) {
            throw ProtocolException("Could not decode JMAP session", error)
        }
    }

    private fun resolveAccountId(session: JmapSession): String =
        session.primaryAccounts[JmapCapabilities.MAIL]
            ?: session.primaryAccounts[JmapCapabilities.CORE]
            ?: session.accounts.keys.firstOrNull()
            ?: throw ProtocolException("No account found in JMAP session")
}

private fun normalizeServerUrl(serverUrl: String): String {
    val trimmed = serverUrl.trim().trimEnd('/')
    if (trimmed.isBlank()) {
        throw ProtocolException("Server URL must not be blank")
    }
    val candidate =
        if (EXPLICIT_URL_SCHEME.containsMatchIn(trimmed)) {
            trimmed
        } else {
            "https://$trimmed"
        }
    return candidate
        .toHttpUrlOrNull()
        ?.toString()
        ?.trimEnd('/')
        ?: throw ProtocolException("Server URL is invalid")
}

private fun Response.throwIfUnauthorized() {
    if (code == HTTP_UNAUTHORIZED) {
        throw AuthenticationException("Session expired")
    }
}

private fun Response.throwIfRateLimited() {
    if (code == HTTP_TOO_MANY_REQUESTS) {
        val retryAfterSeconds =
            header(RETRY_AFTER)?.toLongOrNull()
                ?: DEFAULT_RETRY_AFTER_SECONDS
        throw RateLimitException(retryAfterSeconds * MILLIS_PER_SECOND)
    }
}

private fun Response.throwIfUnsuccessful() {
    if (!isSuccessful) {
        throw NetworkException("JMAP request failed: $code")
    }
}

private fun Response.requireBody(emptyMessage: String): String =
    body.string().ifEmpty { throw ProtocolException(emptyMessage) }

private const val ACCEPT = "Accept"
private const val RETRY_AFTER = "Retry-After"
private const val HTTP_UNAUTHORIZED = 401
private const val HTTP_TOO_MANY_REQUESTS = 429
private const val DEFAULT_RETRY_AFTER_SECONDS = 5L
private const val MILLIS_PER_SECOND = 1_000L
private const val JSON_MEDIA_TYPE_VALUE = "application/json"
private val JSON_MEDIA_TYPE = JSON_MEDIA_TYPE_VALUE.toMediaType()
private val EXPLICIT_URL_SCHEME: Regex =
    Regex("^[A-Za-z][A-Za-z0-9+.-]*://")
