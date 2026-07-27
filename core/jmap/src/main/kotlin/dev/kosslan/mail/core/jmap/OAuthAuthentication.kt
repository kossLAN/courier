package dev.kosslan.mail.core.jmap

import dev.kosslan.mail.core.common.Clock
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route

internal class AuthenticationState(
    initialCredentials: Credentials,
    private val refresher: OAuthTokenRefresher,
    private val clock: Clock,
    private val onOAuthTokensChanged: suspend (OAuthTokens) -> Unit,
) {
    private val refreshMutex: Mutex = Mutex()

    @Volatile
    private var credentials: Credentials = initialCredentials

    suspend fun authorizationHeader(): String {
        val current = credentials
        if (current !is Credentials.Bearer || !current.tokens.needsProactiveRefresh()) {
            return current.authorizationHeader()
        }

        return refreshMutex.withLock {
            val locked = credentials
            if (locked !is Credentials.Bearer || !locked.tokens.needsProactiveRefresh()) {
                locked.authorizationHeader()
            } else {
                try {
                    refreshAndPersist(locked.tokens).authorizationHeader()
                } catch (_: JmapException) {
                    locked.authorizationHeader()
                }
            }
        }
    }

    suspend fun refreshAfterUnauthorized(failedHeader: String?): String? = refreshMutex.withLock {
        val current = credentials
        if (current !is Credentials.Bearer || current.tokens.refreshToken == null) {
            return@withLock null
        }

        val currentHeader = current.authorizationHeader()
        if (failedHeader != currentHeader) {
            return@withLock currentHeader
        }

        try {
            refreshAndPersist(current.tokens).authorizationHeader()
        } catch (_: JmapException) {
            null
        }
    }

    private suspend fun refreshAndPersist(tokens: OAuthTokens): Credentials.Bearer {
        val refreshed = refresher.refresh(tokens)
        onOAuthTokensChanged(refreshed)
        return Credentials.Bearer(refreshed).also { credentials = it }
    }

    private fun OAuthTokens.needsProactiveRefresh(): Boolean {
        val expiry = expiresAtEpochMillis ?: return false
        return refreshToken != null && expiry - clock.nowEpochMillis() <= REFRESH_LEEWAY_MILLIS
    }
}

internal class AuthInterceptor(private val authenticationState: AuthenticationState) :
    Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val header = runBlocking { authenticationState.authorizationHeader() }
        val request =
            chain
                .request()
                .newBuilder()
                .header(AUTHORIZATION, header)
                .build()
        return chain.proceed(request)
    }
}

internal class OAuthAuthenticator(private val authenticationState: AuthenticationState) :
    Authenticator {
    override fun authenticate(route: Route?, response: Response): Request? =
        if (response.responseCount() >= MAX_AUTHENTICATION_ATTEMPTS) {
            null
        } else {
            val failedHeader = response.request.header(AUTHORIZATION)
            runBlocking {
                authenticationState.refreshAfterUnauthorized(failedHeader)
            }?.let { refreshedHeader ->
                response.request.newBuilder().header(AUTHORIZATION, refreshedHeader).build()
            }
        }
}

private fun Response.responseCount(): Int {
    var count = 1
    var preceding = priorResponse
    while (preceding != null) {
        count += 1
        preceding = preceding.priorResponse
    }
    return count
}

private const val AUTHORIZATION: String = "Authorization"
private const val MAX_AUTHENTICATION_ATTEMPTS: Int = 2
private const val REFRESH_LEEWAY_MILLIS: Long = 60_000L
