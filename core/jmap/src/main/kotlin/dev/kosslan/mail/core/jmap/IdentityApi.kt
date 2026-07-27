package dev.kosslan.mail.core.jmap

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Typed Identity/get and Identity/set operations for one connected account. */
public class IdentityApi(private val client: JmapClient) {
    /** Fetches every submission identity for the primary mail account. */
    public suspend fun getIdentities(): List<IdentityDto> = client
        .request {
            call(IdentityGetMethod, IdentityGetArgs(client.accountId))
        }.list

    /** Creates [identity] and returns the server-assigned identity object. */
    public suspend fun createIdentity(identity: IdentityCreate): IdentityDto {
        val response =
            client.request {
                call(
                    IdentitySetMethod,
                    IdentitySetArgs(
                        accountId = client.accountId,
                        create = mapOf(NEW_IDENTITY_CREATION_ID to identity),
                    ),
                )
            }
        response.notCreated[NEW_IDENTITY_CREATION_ID]?.raiseIdentitySetError()
        return response.created[NEW_IDENTITY_CREATION_ID]
            ?: throw ProtocolException("Identity/set omitted the created identity")
    }

    /** Applies mutable [changes] to the identity identified by [id]. */
    public suspend fun updateIdentity(id: String, changes: IdentityPatch) {
        val response =
            client.request {
                call(
                    IdentitySetMethod,
                    IdentitySetArgs(
                        accountId = client.accountId,
                        update = mapOf(id to changes),
                    ),
                )
            }
        response.notUpdated[id]?.raiseIdentitySetError()
    }

    /** Permanently deletes the mutable identity identified by [id]. */
    public suspend fun deleteIdentity(id: String) {
        val response =
            client.request {
                call(
                    IdentitySetMethod,
                    IdentitySetArgs(
                        accountId = client.accountId,
                        destroy = listOf(id),
                    ),
                )
            }
        response.notDestroyed[id]?.raiseIdentitySetError()
    }
}

private fun JsonObject.raiseIdentitySetError(): Nothing {
    val type = this["type"]?.jsonPrimitive?.content ?: "serverFail"
    val description = this["description"]?.jsonPrimitive?.content
    throw MethodErrorException(type, description, this)
}

private const val NEW_IDENTITY_CREATION_ID = "new-identity"
