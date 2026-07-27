package dev.kosslan.mail.core.jmap

import dev.kosslan.mail.core.jmap.stalwart.ContactQueryAdapter
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Typed JMAP Contacts operations for one connected [JmapClient].
 *
 * ContactCard bodies remain opaque RFC 9553 [JsonObject] values at this
 * protocol boundary.
 */
public class ContactApi(private val client: JmapClient) {
    /** Fetches all address books in [accountId]. */
    public suspend fun getAddressBooks(
        accountId: String = client.accountId,
    ): List<AddressBookDto> = client
        .request {
            call(AddressBookGetMethod, AddressBookGetArgs(accountId))
        }.list

    /**
     * Queries contact identifiers without requesting unsupported server sorting.
     *
     * Results must be sorted by display name after [getContacts].
     */
    public suspend fun queryContacts(
        filter: ContactQueryFilter? = null,
        limit: Int = CONTACT_QUERY_LIMIT,
        accountId: String = client.accountId,
    ): List<String> = client
        .request {
            call(
                ContactCardQueryMethod,
                ContactQueryAdapter.arguments(accountId, filter, limit),
            )
        }.ids

    /** Fetches opaque JSContact cards identified by [ids]. */
    public suspend fun getContacts(
        ids: List<String>,
        accountId: String = client.accountId,
    ): List<JsonObject> {
        if (ids.isEmpty()) return emptyList()
        return buildList {
            ids.chunked(client.maxObjectsInGet()).forEach { batch ->
                addAll(
                    client
                        .request {
                            call(
                                ContactCardGetMethod,
                                ContactCardGetArgs(accountId = accountId, ids = batch),
                            )
                        }.list,
                )
            }
        }
    }

    /** Queries and fetches all cards in [addressBookId]. */
    public suspend fun getContactsInBook(
        addressBookId: String,
        accountId: String = client.accountId,
    ): List<JsonObject> = getContacts(
        ids =
            queryContacts(
                ContactQueryFilter(inAddressBook = addressBookId),
                accountId = accountId,
            ),
        accountId = accountId,
    )

    /** Creates [contact] in [addressBookId] and returns the merged server object. */
    public suspend fun createContact(
        contact: JsonObject,
        addressBookId: String,
        accountId: String = client.accountId,
    ): JsonObject {
        val payload =
            buildJsonObject {
                contact.forEach(::put)
                put(
                    "addressBookIds",
                    buildJsonObject { put(addressBookId, JsonPrimitive(true)) },
                )
            }
        val response =
            client.request {
                call(
                    ContactCardSetMethod,
                    ContactCardSetArgs(
                        accountId = accountId,
                        create = mapOf(NEW_CONTACT_CREATION_ID to payload),
                    ),
                )
            }
        response.notCreated[NEW_CONTACT_CREATION_ID]?.raiseContactSetError()
        val created =
            response.created[NEW_CONTACT_CREATION_ID]
                ?: throw ProtocolException("ContactCard/set omitted the created contact")
        return JsonObject(payload + created)
    }

    /** Applies [changes] to the contact identified by [id]. */
    public suspend fun updateContact(
        id: String,
        changes: JsonObject,
        accountId: String = client.accountId,
    ) {
        val response =
            client.request {
                call(
                    ContactCardSetMethod,
                    ContactCardSetArgs(
                        accountId = accountId,
                        update = mapOf(id to changes),
                    ),
                )
            }
        response.notUpdated[id]?.raiseContactSetError()
    }

    /** Permanently destroys contacts identified by [ids]. */
    public suspend fun deleteContacts(ids: List<String>, accountId: String = client.accountId) {
        if (ids.isEmpty()) return
        val response =
            client.request {
                call(
                    ContactCardSetMethod,
                    ContactCardSetArgs(accountId = accountId, destroy = ids),
                )
            }
        ids.firstNotNullOfOrNull(response.notDestroyed::get)?.raiseContactSetError()
    }

    /** Creates an address book named [name]. */
    public suspend fun createAddressBook(
        name: String,
        accountId: String = client.accountId,
    ): AddressBookDto {
        val response =
            client.request {
                call(
                    AddressBookSetMethod,
                    AddressBookSetArgs(
                        accountId = accountId,
                        create =
                            mapOf(
                                NEW_ADDRESS_BOOK_CREATION_ID to
                                    buildJsonObject { put("name", JsonPrimitive(name)) },
                            ),
                    ),
                )
            }
        response.notCreated[NEW_ADDRESS_BOOK_CREATION_ID]?.raiseContactSetError()
        val created =
            response.created[NEW_ADDRESS_BOOK_CREATION_ID]
                ?: throw ProtocolException("AddressBook/set omitted the created address book")
        val id =
            created["id"]?.jsonPrimitive?.content
                ?: throw ProtocolException("AddressBook/set omitted the created address book id")
        return AddressBookDto(id = id, name = name)
    }

    /** Updates only the server-settable fields of address book [id]. */
    public suspend fun updateAddressBook(
        id: String,
        name: String? = null,
        description: String? = null,
        sortOrder: Int? = null,
        isDefault: Boolean? = null,
        accountId: String = client.accountId,
    ) {
        val patch =
            buildJsonObject {
                name?.let { put("name", JsonPrimitive(it)) }
                description?.let { put("description", JsonPrimitive(it)) }
                sortOrder?.let { put("sortOrder", JsonPrimitive(it)) }
                isDefault?.let { put("isDefault", JsonPrimitive(it)) }
            }
        val response =
            client.request {
                call(
                    AddressBookSetMethod,
                    AddressBookSetArgs(accountId = accountId, update = mapOf(id to patch)),
                )
            }
        response.notUpdated[id]?.raiseContactSetError()
    }

    /** Permanently destroys address book [id]. */
    public suspend fun deleteAddressBook(id: String, accountId: String = client.accountId) {
        val response =
            client.request {
                call(
                    AddressBookSetMethod,
                    AddressBookSetArgs(accountId = accountId, destroy = listOf(id)),
                )
            }
        response.notDestroyed[id]?.raiseContactSetError()
    }
}

private fun JsonObject.raiseContactSetError(): Nothing {
    val type = this["type"]?.takeUnless { it is JsonNull }?.jsonPrimitive?.content ?: "serverFail"
    val description = this["description"]?.jsonPrimitive?.content
    throw MethodErrorException(type, description, this)
}

private const val NEW_CONTACT_CREATION_ID = "new-contact"
private const val NEW_ADDRESS_BOOK_CREATION_ID = "new-book"
