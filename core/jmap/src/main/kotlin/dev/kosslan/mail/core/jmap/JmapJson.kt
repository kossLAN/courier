package dev.kosslan.mail.core.jmap

import kotlinx.serialization.json.Json

/** Shared JSON behavior required by the JMAP wire format. */
public object JmapJson {
    /** JSON codec that tolerates server extensions and omits implicit nulls. */
    public val default: Json =
        Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }
}
