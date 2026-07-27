package dev.kosslan.mail.core.common

/** Result returned across data and feature module boundaries. */
public sealed interface AppResult<out Value> {
    /** Successful operation containing [value]. */
    public data class Success<Value>(public val value: Value) : AppResult<Value>

    /** Expected application failure described by [error]. */
    public data class Failure(public val error: AppError) : AppResult<Nothing>
}

/** Stable error taxonomy exposed by repositories to feature code. */
public sealed interface AppError {
    /** Authentication was rejected or is no longer valid. */
    public data class Authentication(public val message: String? = null) : AppError

    /** A network exchange failed before a valid response was available. */
    public data class Network(public val message: String? = null) : AppError

    /** The server asked the client to wait before retrying. */
    public data class RateLimited(public val retryAfterMillis: Long) : AppError

    /** A JMAP method returned a method-level error tuple. */
    public data class Method(public val type: String, public val description: String? = null) :
        AppError

    /** Server data could not be interpreted safely. */
    public data class Protocol(public val message: String? = null) : AppError

    /** The requested operation requires connectivity that is unavailable. */
    public data object Offline : AppError

    /** Local optimistic state conflicts with newer server state. */
    public data class Conflict(public val message: String? = null) : AppError

    /** Private app storage could not complete the requested operation. */
    public data class Storage(public val message: String? = null) : AppError
}

/** Returns the success value or `null` for a failure. */
public fun <Value> AppResult<Value>.getOrNull(): Value? = when (this) {
    is AppResult.Success -> value
    is AppResult.Failure -> null
}
