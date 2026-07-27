package dev.kosslan.mail.core.jmap

import kotlinx.serialization.json.JsonObject

/** Base class for failures raised by the JMAP protocol layer. */
public sealed class JmapException(message: String, cause: Throwable? = null) :
    Exception(message, cause)

/** Authentication failed or an established session expired. */
public class AuthenticationException(message: String, cause: Throwable? = null) :
    JmapException(message, cause)

/** The server or network could not complete an HTTP exchange. */
public class NetworkException(message: String, cause: Throwable? = null) :
    JmapException(message, cause)

/**
 * The server rate-limited a request.
 *
 * @property retryAfterMillis recommended delay before retrying
 */
public class RateLimitException(public val retryAfterMillis: Long) :
    JmapException("Rate limited; retry after $retryAfterMillis ms")

/**
 * A JMAP method response used the `error` tuple.
 *
 * @property type JMAP method error type
 * @property description optional server explanation
 * @property properties complete error object for method-specific fields
 */
public class MethodErrorException(
    public val type: String,
    public val description: String?,
    public val properties: JsonObject,
) : JmapException(description?.let { "$type: $it" } ?: type)

/** A response could not be interpreted as a valid JMAP exchange. */
public class ProtocolException(message: String, cause: Throwable? = null) :
    JmapException(message, cause)
