package dev.kosslan.mail.core.jmap

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** Wire metadata for one JMAP address book. */
@Serializable
public data class AddressBookDto(
    public val id: String,
    public val name: String,
    public val description: String? = null,
    public val isDefault: Boolean = false,
    public val isSubscribed: Boolean = true,
    public val sortOrder: Int = 0,
    public val myRights: JsonObject? = null,
)

/** Filter fields supported by Stalwart's ContactCard/query implementation. */
@Serializable
public data class ContactQueryFilter(
    public val text: String? = null,
    public val inAddressBook: String? = null,
)

@Serializable
internal data class AddressBookGetArgs(val accountId: String, val ids: List<String>? = null)

@Serializable
internal data class AddressBookGetResponse(
    val accountId: String = "",
    val state: String = "",
    val list: List<AddressBookDto> = emptyList(),
    val notFound: List<String> = emptyList(),
)

internal data object AddressBookGetMethod :
    JmapMethod<AddressBookGetArgs, AddressBookGetResponse> {
    override val name: String = "AddressBook/get"
    override val capability: String = JmapCapabilities.CONTACTS
    override val argumentsSerializer = AddressBookGetArgs.serializer()
    override val responseSerializer = AddressBookGetResponse.serializer()
}

@Serializable
internal data class ContactCardQueryArgs(
    val accountId: String,
    val filter: ContactQueryFilter? = null,
    val limit: Int = CONTACT_QUERY_LIMIT,
)

@Serializable
internal data class ContactCardQueryResponse(
    val accountId: String = "",
    val queryState: String = "",
    val canCalculateChanges: Boolean = false,
    val position: Int = 0,
    val ids: List<String> = emptyList(),
    val total: Int = 0,
    val limit: Int? = null,
)

internal data object ContactCardQueryMethod :
    JmapMethod<ContactCardQueryArgs, ContactCardQueryResponse> {
    override val name: String = "ContactCard/query"
    override val capability: String = JmapCapabilities.CONTACTS
    override val argumentsSerializer = ContactCardQueryArgs.serializer()
    override val responseSerializer = ContactCardQueryResponse.serializer()
}

@Serializable
internal data class ContactCardGetArgs(val accountId: String, val ids: List<String>)

@Serializable
internal data class ContactCardGetResponse(
    val accountId: String = "",
    val state: String = "",
    val list: List<JsonObject> = emptyList(),
    val notFound: List<String> = emptyList(),
)

internal data object ContactCardGetMethod :
    JmapMethod<ContactCardGetArgs, ContactCardGetResponse> {
    override val name: String = "ContactCard/get"
    override val capability: String = JmapCapabilities.CONTACTS
    override val argumentsSerializer = ContactCardGetArgs.serializer()
    override val responseSerializer = ContactCardGetResponse.serializer()
}

@Serializable
internal data class ContactCardSetArgs(
    val accountId: String,
    val create: Map<String, JsonObject>? = null,
    val update: Map<String, JsonObject>? = null,
    val destroy: List<String>? = null,
)

@Serializable
internal data class ContactCardSetResponse(
    val accountId: String = "",
    val oldState: String = "",
    val newState: String = "",
    val created: Map<String, JsonObject> = emptyMap(),
    val updated: Map<String, JsonObject?> = emptyMap(),
    val destroyed: List<String> = emptyList(),
    val notCreated: Map<String, JsonObject> = emptyMap(),
    val notUpdated: Map<String, JsonObject> = emptyMap(),
    val notDestroyed: Map<String, JsonObject> = emptyMap(),
)

internal data object ContactCardSetMethod :
    JmapMethod<ContactCardSetArgs, ContactCardSetResponse> {
    override val name: String = "ContactCard/set"
    override val capability: String = JmapCapabilities.CONTACTS
    override val argumentsSerializer = ContactCardSetArgs.serializer()
    override val responseSerializer = ContactCardSetResponse.serializer()
}

@Serializable
internal data class AddressBookSetArgs(
    val accountId: String,
    val create: Map<String, JsonObject>? = null,
    val update: Map<String, JsonObject>? = null,
    val destroy: List<String>? = null,
)

@Serializable
internal data class AddressBookSetResponse(
    val accountId: String = "",
    val oldState: String = "",
    val newState: String = "",
    val created: Map<String, JsonObject> = emptyMap(),
    val updated: Map<String, JsonObject?> = emptyMap(),
    val destroyed: List<String> = emptyList(),
    val notCreated: Map<String, JsonObject> = emptyMap(),
    val notUpdated: Map<String, JsonObject> = emptyMap(),
    val notDestroyed: Map<String, JsonObject> = emptyMap(),
)

internal data object AddressBookSetMethod :
    JmapMethod<AddressBookSetArgs, AddressBookSetResponse> {
    override val name: String = "AddressBook/set"
    override val capability: String = JmapCapabilities.CONTACTS
    override val argumentsSerializer = AddressBookSetArgs.serializer()
    override val responseSerializer = AddressBookSetResponse.serializer()
}

internal const val CONTACT_QUERY_LIMIT: Int = 1_000
