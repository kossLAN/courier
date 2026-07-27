package dev.kosslan.mail.core.data.mail

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.jmap.AuthenticationException
import dev.kosslan.mail.core.jmap.JmapException
import dev.kosslan.mail.core.jmap.MethodErrorException
import dev.kosslan.mail.core.jmap.NetworkException
import dev.kosslan.mail.core.jmap.ProtocolException
import dev.kosslan.mail.core.jmap.RateLimitException
import java.io.IOException
import java.time.DateTimeException
import kotlinx.serialization.SerializationException

internal suspend fun <Value> mailResult(block: suspend () -> Value): AppResult<Value> = try {
    AppResult.Success(block())
} catch (error: JmapException) {
    AppResult.Failure(error.toAppError())
} catch (error: DateTimeException) {
    AppResult.Failure(AppError.Protocol(error.message))
} catch (error: SerializationException) {
    AppResult.Failure(AppError.Protocol(error.message))
} catch (error: IllegalArgumentException) {
    AppResult.Failure(AppError.Protocol(error.message))
} catch (error: IllegalStateException) {
    // JmapClient/BlobClient guard "not connected" with check(); a background tap
    // on cached content must degrade to an error state, not kill the process.
    AppResult.Failure(AppError.Protocol(error.message))
} catch (error: IOException) {
    AppResult.Failure(AppError.Network(error.message))
}

private fun JmapException.toAppError(): AppError = when (this) {
    is AuthenticationException -> AppError.Authentication(message)
    is NetworkException -> AppError.Network(message)
    is RateLimitException -> AppError.RateLimited(retryAfterMillis)
    is MethodErrorException -> AppError.Method(type, description)
    is ProtocolException -> AppError.Protocol(message)
}
