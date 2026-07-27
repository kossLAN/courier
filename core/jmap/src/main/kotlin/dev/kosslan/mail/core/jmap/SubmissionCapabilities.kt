package dev.kosslan.mail.core.jmap

import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** Maximum FUTURERELEASE delay advertised by this client's current session. */
public fun JmapClient.maxDelayedSendSeconds(): Long = currentSession
    ?.capabilities
    ?.get(JmapCapabilities.SUBMISSION)
    ?.get("maxDelayedSend")
    ?.jsonPrimitive
    ?.longOrNull
    ?: 0L

/** Whether this client's current session advertises usable FUTURERELEASE support. */
public fun JmapClient.hasDelayedSend(): Boolean {
    val submission =
        currentSession?.capabilities?.get(JmapCapabilities.SUBMISSION)
            ?: return false
    val extensions = submission["submissionExtensions"]?.jsonObject
    val hasFutureRelease =
        extensions?.keys?.any { extension ->
            extension.equals(FUTURE_RELEASE_EXTENSION, ignoreCase = true)
        } == true
    return hasFutureRelease && maxDelayedSendSeconds() > 0
}

private const val FUTURE_RELEASE_EXTENSION = "FUTURERELEASE"
