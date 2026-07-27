package dev.kosslan.mail.core.jmap

import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * Maximum number of object identifiers accepted by one JMAP get call.
 *
 * A conservative fallback keeps calls bounded when an incomplete server
 * session omits the RFC 8620 property.
 */
public fun JmapClient.maxObjectsInGet(): Int = currentSession
    ?.capabilities
    ?.get(JmapCapabilities.CORE)
    ?.get("maxObjectsInGet")
    ?.jsonPrimitive
    ?.intOrNull
    ?.takeIf { it > 0 }
    ?: DEFAULT_MAX_OBJECTS_IN_GET

private const val DEFAULT_MAX_OBJECTS_IN_GET: Int = 500
