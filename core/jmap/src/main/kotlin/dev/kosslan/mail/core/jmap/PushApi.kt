package dev.kosslan.mail.core.jmap

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive

/** RFC 8620 PushSubscription operations for one authenticated JMAP session. */
public class PushApi(private val client: JmapClient) {
    /** Lists every push subscription visible in the current session. */
    public suspend fun listSubscriptions(): List<PushSubscriptionDto> = client
        .request {
            call(PushSubscriptionGetMethod, PushSubscriptionGetArgs())
        }.list

    /** Creates a relay-backed subscription and returns its server-assigned id. */
    public suspend fun createSubscription(
        deviceClientId: String,
        url: String,
        types: List<String>,
        expires: String?,
    ): String {
        val response =
            client.request {
                call(
                    PushSubscriptionSetMethod,
                    PushSubscriptionSetArgs(
                        create =
                            mapOf(
                                NEW_PUSH_CREATION_ID to
                                    PushSubscriptionCreate(
                                        deviceClientId = deviceClientId,
                                        url = url,
                                        types = types,
                                        expires = expires,
                                    ),
                            ),
                    ),
                )
            }
        response.notCreated[NEW_PUSH_CREATION_ID]?.raisePushSetError()
        return response.created[NEW_PUSH_CREATION_ID]?.id
            ?: throw ProtocolException("PushSubscription/set omitted the created subscription")
    }

    /** Pushes mutable subscription fields forward, returning false when rejected. */
    public suspend fun updateSubscription(
        id: String,
        expires: String? = null,
        types: List<String>? = null,
    ): Boolean {
        val response =
            client.request {
                call(
                    PushSubscriptionSetMethod,
                    PushSubscriptionSetArgs(
                        update =
                            mapOf(
                                id to
                                    PushSubscriptionPatch(
                                        expires = expires,
                                        types = types,
                                    ),
                            ),
                    ),
                )
            }
        return response.notUpdated[id] == null && response.updated.containsKey(id)
    }

    /** Finalizes one pending subscription with the relay-delivered verification code. */
    public suspend fun verifySubscription(id: String, verificationCode: String) {
        val response =
            client.request {
                call(
                    PushSubscriptionSetMethod,
                    PushSubscriptionSetArgs(
                        update =
                            mapOf(
                                id to
                                    PushSubscriptionPatch(
                                        verificationCode = verificationCode,
                                    ),
                            ),
                    ),
                )
            }
        response.notUpdated[id]?.raisePushSetError()
        if (!response.updated.containsKey(id)) {
            throw ProtocolException("PushSubscription/set omitted the verified subscription")
        }
    }

    /** Permanently destroys one push subscription. */
    public suspend fun destroySubscription(id: String) {
        val response =
            client.request {
                call(
                    PushSubscriptionSetMethod,
                    PushSubscriptionSetArgs(destroy = listOf(id)),
                )
            }
        response.notDestroyed[id]?.raisePushSetError()
    }
}

private fun JsonObject.raisePushSetError(): Nothing {
    val type = this["type"]?.jsonPrimitive?.content ?: "serverFail"
    val description = this["description"]?.jsonPrimitive?.content
    throw MethodErrorException(type, description, this)
}

private const val NEW_PUSH_CREATION_ID = "new-push"
