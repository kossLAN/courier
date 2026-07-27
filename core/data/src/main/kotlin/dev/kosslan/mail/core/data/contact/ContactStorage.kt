package dev.kosslan.mail.core.data.contact

import dev.kosslan.mail.core.database.AccountMailStore
import dev.kosslan.mail.core.database.StoredAddressBook
import dev.kosslan.mail.core.database.StoredContactCard
import kotlinx.coroutines.flow.Flow

internal interface ContactStorage {
    fun observeAddressBooks(): Flow<List<StoredAddressBook>>

    suspend fun replaceAddressBooks(accountId: String, addressBooks: List<StoredAddressBook>)

    fun observeContacts(): Flow<List<StoredContactCard>>

    suspend fun replaceContacts(accountId: String, contacts: List<StoredContactCard>)

    suspend fun upsertContact(contact: StoredContactCard)

    suspend fun deleteContacts(accountId: String, ids: Set<String>)
}

internal class DatabaseContactStorage(private val store: AccountMailStore) : ContactStorage {
    override fun observeAddressBooks(): Flow<List<StoredAddressBook>> = store.observeAddressBooks()

    override suspend fun replaceAddressBooks(
        accountId: String,
        addressBooks: List<StoredAddressBook>,
    ) {
        store.replaceAddressBooks(accountId, addressBooks)
    }

    override fun observeContacts(): Flow<List<StoredContactCard>> = store.observeContactCards()

    override suspend fun replaceContacts(accountId: String, contacts: List<StoredContactCard>) {
        store.replaceContactCards(accountId, contacts)
    }

    override suspend fun upsertContact(contact: StoredContactCard) {
        store.upsertContactCard(contact)
    }

    override suspend fun deleteContacts(accountId: String, ids: Set<String>) {
        store.deleteContactCards(accountId, ids)
    }
}
