package dev.kosslan.mail.core.data.contact

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.database.StoredAddressBook
import dev.kosslan.mail.core.database.StoredContactCard
import dev.kosslan.mail.core.jmap.AddressBookDto
import dev.kosslan.mail.core.jmap.ContactQueryFilter
import dev.kosslan.mail.core.model.AddressBookKey
import dev.kosslan.mail.core.model.ContactDraft
import dev.kosslan.mail.core.model.ContactEmail
import dev.kosslan.mail.core.model.ContactKey
import dev.kosslan.mail.core.model.ContactKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

class DefaultContactRepositoryTest {
    @Test
    @DisplayName("should load address books")
    fun loadsAddressBooks() = runTest {
        val remote =
            FakeContactRemoteDataSource(
                addressBooks = listOf(AddressBookDto(id = "ab-1", name = "Personal")),
            )
        val repository = repository(remote = remote)

        assertTrue(repository.refresh() is AppResult.Success)

        assertEquals(
            listOf("Personal"),
            repository.observeAddressBooks().first().map { it.name },
        )
    }

    @Test
    @DisplayName("should query and fetch contacts")
    fun queriesAndFetchesContacts() = runTest {
        val remote =
            FakeContactRemoteDataSource(
                contactIds = listOf("c1", "c2"),
                contacts =
                    listOf(
                        contact("c1", "John One", "john@example.com"),
                        contact("c2", "Jane Two", "jane@example.com"),
                    ),
            )
        val repository = repository(remote = remote)

        assertTrue(
            repository.refresh(ContactFilter(text = "john")) is AppResult.Success,
        )

        assertEquals("john", remote.lastFilter?.text)
        assertEquals(
            listOf("Jane Two", "John One"),
            repository.observeContacts().first().map {
                it.displayName
            },
        )
    }

    @Test
    @DisplayName("should handle empty results")
    fun handlesEmptyResults() = runTest {
        val remote = FakeContactRemoteDataSource(contactIds = emptyList())
        val repository = repository(remote = remote)

        assertTrue(repository.refresh() is AppResult.Success)

        assertTrue(repository.observeContacts().first().isEmpty())
        assertEquals(0, remote.getContactsCalls)
    }

    @Test
    @DisplayName("should create and append to list")
    fun createsAndAppendsToList() = runTest {
        val storage = FakeContactStorage()
        storage.replaceContacts(
            "acc-1",
            listOf(contact("c1", "Existing", "existing@example.com").toStored("acc-1")),
        )
        val remote =
            FakeContactRemoteDataSource(
                createdContact = contact("c-new", "Jane", "jane@example.com"),
            )
        val repository = repository(storage, remote)

        val result =
            repository.createContact(
                draft =
                    ContactDraft(
                        displayName = "Jane",
                        emails = listOf(ContactEmail(id = "e0", address = "jane@example.com")),
                    ),
                addressBook = AddressBookKey("acc-1", "ab-1"),
            )

        assertTrue(result is AppResult.Success)
        assertEquals(
            listOf("Existing", "Jane"),
            repository.observeContacts().first().map {
                it.displayName
            },
        )
    }

    @Test
    @DisplayName("should update and merge changes in state")
    fun updatesAndMergesChangesInState() = runTest {
        val storage = FakeContactStorage()
        storage.replaceContacts(
            "acc-1",
            listOf(contact("c1", "Individual", "one@example.com").toStored("acc-1")),
        )
        val repository = repository(storage, FakeContactRemoteDataSource())

        val result =
            repository.updateContact(
                contact = ContactKey("acc-1", "c1"),
                draft =
                    ContactDraft(
                        displayName = "Organization",
                        kind = ContactKind.ORG,
                        emails = listOf(ContactEmail(id = "e0", address = "one@example.com")),
                    ),
                addressBook = AddressBookKey("acc-1", "ab-1"),
            )

        assertTrue(result is AppResult.Success)
        val updated = repository.observeContacts().first().single()
        assertEquals("Organization", updated.displayName)
        assertEquals(ContactKind.ORG, updated.kind)
    }

    @Test
    fun `updates a shared contact on its owning JMAP account`() = runTest {
        val storage = FakeContactStorage()
        storage.replaceContacts(
            "acc-shared",
            listOf(contact("c1", "Shared", "shared@example.com").toStored("acc-shared")),
        )
        val remote = FakeContactRemoteDataSource()
        val repository = repository(storage, remote)

        val result =
            repository.updateContact(
                contact = ContactKey("acc-shared", "c1"),
                draft =
                    ContactDraft(
                        displayName = "Shared Updated",
                        emails = listOf(ContactEmail("e0", "shared@example.com")),
                    ),
                addressBook = AddressBookKey("acc-shared", "book-shared"),
            )

        assertTrue(result is AppResult.Success)
        assertEquals("acc-shared", remote.updatedAccountId)
        assertEquals("Shared Updated", repository.observeContacts().first().single().displayName)
    }

    @Test
    @DisplayName("should remove from list")
    fun removesFromList() = runTest {
        val storage = FakeContactStorage()
        storage.replaceContacts(
            "acc-1",
            listOf(
                contact("c1", "One", "one@example.com").toStored("acc-1"),
                contact("c2", "Two", "two@example.com").toStored("acc-1"),
            ),
        )
        val remote = FakeContactRemoteDataSource()
        val repository = repository(storage, remote)

        val result = repository.deleteContacts(listOf(ContactKey("acc-1", "c1")))

        assertTrue(result is AppResult.Success)
        assertEquals(listOf("c2"), repository.observeContacts().first().map { it.key.id })
        assertEquals(listOf("c1"), remote.deletedIds)
    }

    private fun repository(
        storage: FakeContactStorage = FakeContactStorage(),
        remote: FakeContactRemoteDataSource,
    ): DefaultContactRepository = DefaultContactRepository(
        storage = storage,
        remote = remote,
    )
}

private class FakeContactStorage : ContactStorage {
    private val addressBooks = MutableStateFlow<List<StoredAddressBook>>(emptyList())
    private val contacts = MutableStateFlow<List<StoredContactCard>>(emptyList())

    override fun observeAddressBooks(): Flow<List<StoredAddressBook>> = addressBooks

    override suspend fun replaceAddressBooks(
        accountId: String,
        addressBooks: List<StoredAddressBook>,
    ) {
        this.addressBooks.value =
            this.addressBooks.value.filterNot { it.accountId == accountId } + addressBooks
    }

    override fun observeContacts(): Flow<List<StoredContactCard>> = contacts

    override suspend fun replaceContacts(accountId: String, contacts: List<StoredContactCard>) {
        this.contacts.value = this.contacts.value.filterNot { it.accountId == accountId } + contacts
    }

    override suspend fun upsertContact(contact: StoredContactCard) {
        contacts.value = contacts.value.filterNot {
            it.accountId == contact.accountId && it.id == contact.id
        } + contact
    }

    override suspend fun deleteContacts(accountId: String, ids: Set<String>) {
        contacts.value = contacts.value.filterNot { it.accountId == accountId && it.id in ids }
    }
}

private class FakeContactRemoteDataSource(
    var addressBooks: List<AddressBookDto> = emptyList(),
    var contactIds: List<String> = emptyList(),
    var contacts: List<JsonObject> = emptyList(),
    var createdContact: JsonObject = contact("c-new", "Created", "created@example.com"),
) : ContactRemoteDataSource {
    override val primaryAccountId: String = "acc-1"
    var lastFilter: ContactQueryFilter? = null
    var getContactsCalls: Int = 0
    var deletedIds: List<String> = emptyList()
    var updatedAccountId: String? = null

    override fun contactAccountIds(): List<String> = listOf(primaryAccountId)

    override suspend fun getAddressBooks(accountId: String): List<AddressBookDto> = addressBooks

    override suspend fun queryContacts(
        filter: ContactQueryFilter?,
        accountId: String,
    ): List<String> {
        lastFilter = filter
        return contactIds
    }

    override suspend fun getContacts(ids: List<String>, accountId: String): List<JsonObject> {
        getContactsCalls += 1
        return contacts.filter { it["id"]?.toString()?.trim('"') in ids }
    }

    override suspend fun createContact(
        contact: JsonObject,
        addressBookId: String,
        accountId: String,
    ): JsonObject = createdContact

    override suspend fun updateContact(id: String, changes: JsonObject, accountId: String) {
        updatedAccountId = accountId
    }

    override suspend fun deleteContacts(ids: List<String>, accountId: String) {
        deletedIds = ids
    }

    override suspend fun createAddressBook(name: String, accountId: String): AddressBookDto =
        AddressBookDto("ab-new", name)

    override suspend fun updateAddressBook(id: String, name: String, accountId: String) = Unit

    override suspend fun deleteAddressBook(id: String, accountId: String) = Unit
}

private fun contact(id: String, name: String, email: String): JsonObject = Json
    .parseToJsonElement(
        """
            {
              "id":"$id",
              "addressBookIds":{"ab-1":true},
              "kind":"individual",
              "name":{"full":"$name","components":[{"kind":"given","value":"$name"}]},
              "emails":{"e0":{"address":"$email"}}
            }
        """.trimIndent(),
    ).jsonObject

private fun JsonObject.toStored(accountId: String): StoredContactCard = toStoredContact(accountId)
