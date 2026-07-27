package dev.kosslan.mail.core.data.contact

import dev.kosslan.mail.core.jmap.AddressBookDto
import dev.kosslan.mail.core.jmap.ContactApi
import dev.kosslan.mail.core.jmap.ContactQueryFilter
import dev.kosslan.mail.core.jmap.JmapCapabilities
import dev.kosslan.mail.core.jmap.JmapClient
import kotlinx.serialization.json.JsonObject

internal interface ContactRemoteDataSource {
    val primaryAccountId: String

    fun contactAccountIds(): List<String>

    suspend fun getAddressBooks(accountId: String): List<AddressBookDto>

    suspend fun queryContacts(filter: ContactQueryFilter?, accountId: String): List<String>

    suspend fun getContacts(ids: List<String>, accountId: String): List<JsonObject>

    suspend fun createContact(
        contact: JsonObject,
        addressBookId: String,
        accountId: String,
    ): JsonObject

    suspend fun updateContact(id: String, changes: JsonObject, accountId: String)

    suspend fun deleteContacts(ids: List<String>, accountId: String)

    suspend fun createAddressBook(name: String, accountId: String): AddressBookDto

    suspend fun updateAddressBook(id: String, name: String, accountId: String)

    suspend fun deleteAddressBook(id: String, accountId: String)
}

internal class JmapContactRemoteDataSource(
    private val client: JmapClient,
    private val api: ContactApi,
) : ContactRemoteDataSource {
    override val primaryAccountId: String
        get() = client.accountId

    override fun contactAccountIds(): List<String> {
        val session = client.currentSession ?: return emptyList()
        val primary = primaryAccountId
        val shared =
            session.accounts
                .filter { (id, account) ->
                    id != primary && JmapCapabilities.CONTACTS in account.accountCapabilities
                }.keys
        return listOf(primary) + shared
    }

    override suspend fun getAddressBooks(accountId: String): List<AddressBookDto> =
        api.getAddressBooks(accountId)

    override suspend fun queryContacts(
        filter: ContactQueryFilter?,
        accountId: String,
    ): List<String> = api.queryContacts(filter = filter, accountId = accountId)

    override suspend fun getContacts(ids: List<String>, accountId: String): List<JsonObject> =
        api.getContacts(ids, accountId)

    override suspend fun createContact(
        contact: JsonObject,
        addressBookId: String,
        accountId: String,
    ): JsonObject = api.createContact(contact, addressBookId, accountId)

    override suspend fun updateContact(id: String, changes: JsonObject, accountId: String) {
        api.updateContact(id, changes, accountId)
    }

    override suspend fun deleteContacts(ids: List<String>, accountId: String) {
        api.deleteContacts(ids, accountId)
    }

    override suspend fun createAddressBook(name: String, accountId: String): AddressBookDto =
        api.createAddressBook(name, accountId)

    override suspend fun updateAddressBook(id: String, name: String, accountId: String) {
        api.updateAddressBook(id = id, name = name, accountId = accountId)
    }

    override suspend fun deleteAddressBook(id: String, accountId: String) {
        api.deleteAddressBook(id, accountId)
    }
}
