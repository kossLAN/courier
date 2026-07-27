package dev.kosslan.mail.core.jmap

import kotlin.math.min
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.retryWhen
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources

/**
 * One RFC 8620 state-change event keyed by account id and JMAP data type.
 *
 * Each inner value is the new state token for its data type.
 */
@Serializable
public data class StateChange(public val changed: Map<String, Map<String, String>>)

internal class StateChangeClient(private val httpClient: OkHttpClient, private val json: Json) {
    fun observe(eventSourceTemplate: String): Flow<StateChange> =
        observeOnce(eventSourceTemplate.expandEventSourceTemplate())
            .retryWhen { cause, attempt ->
                if (cause is AuthenticationException) {
                    false
                } else {
                    delay(reconnectDelayMillis(attempt))
                    true
                }
            }

    private fun observeOnce(url: String): Flow<StateChange> = callbackFlow {
        val request = Request.Builder().url(url).build()
        val source =
            EventSources.createFactory(httpClient).newEventSource(
                request,
                object : EventSourceListener() {
                    override fun onEvent(
                        eventSource: EventSource,
                        id: String?,
                        type: String?,
                        data: String,
                    ) {
                        try {
                            trySend(json.decodeFromString(StateChange.serializer(), data))
                        } catch (error: SerializationException) {
                            close(ProtocolException("Could not decode JMAP state change", error))
                        }
                    }

                    override fun onClosed(eventSource: EventSource) {
                        close(NetworkException("JMAP event source closed"))
                    }

                    override fun onFailure(
                        eventSource: EventSource,
                        t: Throwable?,
                        response: Response?,
                    ) {
                        val failure =
                            if (response?.code == HTTP_UNAUTHORIZED) {
                                AuthenticationException("Session expired")
                            } else {
                                NetworkException(
                                    "JMAP event source failed",
                                    t,
                                )
                            }
                        close(failure)
                    }
                },
            )
        awaitClose(source::cancel)
    }
}

private fun String.expandEventSourceTemplate(): String = replace("{types}", "*")
    .replace("{closeafter}", "no")
    .replace("{ping}", "30")

private fun reconnectDelayMillis(attempt: Long): Long {
    val multiplier = 1L shl attempt.coerceAtMost(MAX_BACKOFF_SHIFT).toInt()
    return min(INITIAL_RECONNECT_MILLIS * multiplier, MAX_RECONNECT_MILLIS)
}

private const val HTTP_UNAUTHORIZED = 401
private const val INITIAL_RECONNECT_MILLIS = 1_000L
private const val MAX_RECONNECT_MILLIS = 30_000L
private const val MAX_BACKOFF_SHIFT = 5L
