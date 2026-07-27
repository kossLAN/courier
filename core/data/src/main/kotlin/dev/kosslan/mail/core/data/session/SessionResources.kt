package dev.kosslan.mail.core.data.session

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.common.Clock
import dev.kosslan.mail.core.data.auth.AccountCredentials
import dev.kosslan.mail.core.jmap.AuthenticationException
import dev.kosslan.mail.core.jmap.JmapException
import dev.kosslan.mail.core.jmap.MethodErrorException
import dev.kosslan.mail.core.jmap.NetworkException
import dev.kosslan.mail.core.jmap.ProtocolException
import dev.kosslan.mail.core.jmap.RateLimitException
import dev.kosslan.mail.core.model.AccountFeatureAvailability
import dev.kosslan.mail.core.model.AccountSummary
import java.security.SecureRandom
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow

internal data class SessionResources(val client: SessionClient, val scope: CoroutineScope) {
    fun close() {
        client.close()
        scope.cancel()
    }
}

internal fun SessionClientFactory.createResources(
    credentials: AccountCredentials,
    accountDispatcher: CoroutineContext,
): SessionResources = SessionResources(
    client = create(credentials),
    scope =
        CoroutineScope(
            SupervisorJob() +
                accountDispatcher +
                CoroutineName(credentials.accountId),
        ),
)

internal fun ConnectedAccount.toAccountSummary(
    credentials: AccountCredentials,
    existing: AccountSummary?,
    clock: Clock,
): AccountSummary = AccountSummary(
    id = credentials.accountId,
    serverUrl = credentials.serverUrl,
    username = credentials.username,
    displayName = displayName.ifBlank { existing?.displayName ?: credentials.username },
    email = email.ifBlank { existing?.email ?: credentials.username },
    lastLoginAtEpochMillis = existing?.lastLoginAtEpochMillis ?: clock.nowEpochMillis(),
    isConnected = true,
    hasError = false,
)

internal fun MutableStateFlow<Map<String, AccountSessionState>>.publish(
    accountId: String,
    status: AccountSessionStatus,
    error: AppError? = null,
    features: AccountFeatureAvailability = AccountFeatureAvailability(),
) {
    value = value + (accountId to AccountSessionState(accountId, status, error, features))
}

internal fun AccountSummary.notificationLabel(): String =
    displayName.ifBlank { email.ifBlank { username } }

internal fun AppResult<*>.toUnitResult(): AppResult<Unit> = when (this) {
    is AppResult.Success -> AppResult.Success(Unit)
    is AppResult.Failure -> this
}

internal fun randomDeviceClientId(): String {
    val bytes = ByteArray(DEVICE_CLIENT_ID_BYTES)
    SecureRandom().nextBytes(bytes)
    return bytes.joinToString(separator = "") { byte ->
        "%02x".format(byte.toInt() and UNSIGNED_BYTE_MASK)
    }
}

internal suspend fun connectResources(
    resources: SessionResources,
    publishFailure: suspend (AppError) -> Unit,
): AppResult<ConnectedAccount> = try {
    AppResult.Success(resources.client.connect())
} catch (error: JmapException) {
    failConnection(resources, error.toAppError(), publishFailure)
} catch (_: CredentialPersistenceException) {
    failConnection(resources, AppError.Storage(), publishFailure)
}

private suspend fun failConnection(
    resources: SessionResources,
    error: AppError,
    publishFailure: suspend (AppError) -> Unit,
): AppResult.Failure {
    resources.close()
    publishFailure(error)
    return AppResult.Failure(error)
}

private fun JmapException.toAppError(): AppError = when (this) {
    is AuthenticationException -> AppError.Authentication(message)
    is NetworkException -> AppError.Network(message)
    is RateLimitException -> AppError.RateLimited(retryAfterMillis)
    is MethodErrorException -> AppError.Method(type, description)
    is ProtocolException -> AppError.Protocol(message)
}

internal const val SESSION_ERROR_MESSAGE: String = "Account connection failed"

private const val DEVICE_CLIENT_ID_BYTES = 16
private const val UNSIGNED_BYTE_MASK = 0xff
