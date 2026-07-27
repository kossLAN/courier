package dev.kosslan.mail.core.data.contact

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.mail.mailResult
import dev.kosslan.mail.core.jmap.ContactQueryFilter
import dev.kosslan.mail.core.model.AddressBook
import dev.kosslan.mail.core.model.AddressBookKey
import dev.kosslan.mail.core.model.Contact
import dev.kosslan.mail.core.model.ContactDraft
import dev.kosslan.mail.core.model.ContactKey
import dev.kosslan.mail.core.model.ContactSuggestion
import dev.kosslan.mail.lib.vcard.contactsToVCard
import dev.kosslan.mail.lib.vcard.detectDuplicates
import dev.kosslan.mail.lib.vcard.parseVCard
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject

@Suppress("TooManyFunctions") // One cache-first implementation for the cohesive contacts boundary.
internal class DefaultContactRepository(
    private val storage: ContactStorage,
    private val remote: ContactRemoteDataSource,
) : ContactRepository {
    override fun observeAddressBooks(): Flow<List<AddressBook>> =
        storage.observeAddressBooks().map { addressBooks ->
            addressBooks.map { it.toDomain() }
        }

    override fun observeContacts(): Flow<List<Contact>> =
        storage.observeContacts().map { contacts ->
            contacts
                .map { it.toDomainContact() }
                .sortedWith(
                    compareBy<Contact, String>(String.CASE_INSENSITIVE_ORDER) {
                        it.displayName
                    }
                        .thenBy { it.key.accountId }
                        .thenBy { it.key.id },
                )
        }

    override fun autocomplete(query: String, limit: Int): Flow<List<ContactSuggestion>> =
        observeContacts().map { contacts ->
            val needle = query.substringAfterLast(',').trim().lowercase()
            contacts
                .asSequence()
                .filterNot(Contact::isGroup)
                .flatMap { contact ->
                    contact.emails.asSequence().map { email ->
                        ContactSuggestion(
                            contact = contact.key,
                            displayName = contact.displayName,
                            email = email.address,
                        )
                    }
                }.filter { suggestion ->
                    needle.isNotEmpty() &&
                        (
                            suggestion.displayName.lowercase().contains(needle) ||
                                suggestion.email.lowercase().contains(needle)
                            )
                }.take(limit)
                .toList()
        }

    // Screen entry and the session-wide sync pass can refresh concurrently;
    // each pass is read-then-replace, so single-flight it to keep an older
    // snapshot from overwriting a newer one.
    private val refreshMutex = Mutex()

    override suspend fun refresh(filter: ContactFilter?): AppResult<Unit> = refreshMutex.withLock {
        mailResult {
            remote.contactAccountIds().distinct().forEach { accountId ->
                refreshAccount(accountId, filter)
            }
        }
    }

    override suspend fun createContact(
        draft: ContactDraft,
        addressBook: AddressBookKey,
    ): AppResult<Contact> = mailResult {
        require(draft.displayName.isNotBlank() || draft.emails.isNotEmpty()) {
            "A contact needs a name or email"
        }
        val created =
            remote.createContact(draft.toJson(), addressBook.id, addressBook.accountId)
        val stored = created.toStoredContact(addressBook.accountId)
        storage.upsertContact(stored)
        stored.toDomainContact()
    }

    override suspend fun updateContact(
        contact: ContactKey,
        draft: ContactDraft,
        addressBook: AddressBookKey,
    ): AppResult<Unit> = mailResult {
        require(contact.accountId == addressBook.accountId) {
            "A contact cannot move between JMAP accounts"
        }
        val changes =
            JsonObject(
                draft.toJson() +
                    (
                        "addressBookIds" to
                            buildJsonObject {
                                put(addressBook.id, JsonPrimitive(true))
                            }
                        ),
            )
        remote.updateContact(contact.id, changes, contact.accountId)
        val current =
            storage
                .observeContacts()
                .first()
                .firstOrNull {
                    it.accountId == contact.accountId && it.id == contact.id
                } ?: error("Contact is not cached")
        val merged =
            JsonObject(
                Json.parseToJsonElement(current.payloadJson).jsonObject + changes,
            )
        storage.upsertContact(merged.toStoredContact(contact.accountId))
    }

    override suspend fun deleteContacts(contacts: List<ContactKey>): AppResult<Unit> = mailResult {
        contacts.groupBy(ContactKey::accountId).forEach { (accountId, accountContacts) ->
            val ids = accountContacts.map(ContactKey::id)
            remote.deleteContacts(ids, accountId)
            storage.deleteContacts(accountId, ids.toSet())
        }
    }

    override suspend fun importVCard(value: String, addressBook: AddressBookKey): AppResult<Int> =
        mailResult {
            val incoming = parseVCard(value)
            val existing =
                storage
                    .observeContacts()
                    .first()
                    .filter { it.accountId == addressBook.accountId }
                    .map { Json.parseToJsonElement(it.payloadJson).jsonObject }
            val duplicates = detectDuplicates(existing, incoming)
            var imported = 0
            incoming.forEachIndexed { index, contact ->
                if (index !in duplicates) {
                    val clean = JsonObject(contact - "id" - "addressBookIds")
                    val created =
                        remote.createContact(clean, addressBook.id, addressBook.accountId)
                    storage.upsertContact(created.toStoredContact(addressBook.accountId))
                    imported += 1
                }
            }
            imported
        }

    override suspend fun exportVCard(contactIds: Set<String>): AppResult<String> = mailResult {
        val contacts =
            storage
                .observeContacts()
                .first()
                .filter { contactIds.isEmpty() || it.id in contactIds }
                .map { Json.parseToJsonElement(it.payloadJson).jsonObject }
        contactsToVCard(contacts)
    }

    override suspend fun createAddressBook(name: String): AppResult<AddressBook> = mailResult {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Address book name is required" }
        val created = remote.createAddressBook(trimmed, remote.primaryAccountId)
        refreshAddressBooks(remote.primaryAccountId)
        created.toStored(remote.primaryAccountId).toDomain()
    }

    override suspend fun renameAddressBook(
        addressBook: AddressBookKey,
        name: String,
    ): AppResult<Unit> = mailResult {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Address book name is required" }
        remote.updateAddressBook(addressBook.id, trimmed, addressBook.accountId)
        refreshAddressBooks(addressBook.accountId)
    }

    override suspend fun deleteAddressBook(addressBook: AddressBookKey): AppResult<Unit> =
        mailResult {
            remote.deleteAddressBook(addressBook.id, addressBook.accountId)
            refreshAddressBooks(addressBook.accountId)
            refreshContacts(addressBook.accountId, null)
        }

    private suspend fun refreshAccount(accountId: String, filter: ContactFilter?) {
        refreshAddressBooks(accountId)
        refreshContacts(accountId, filter)
    }

    private suspend fun refreshAddressBooks(accountId: String) {
        storage.replaceAddressBooks(
            accountId,
            remote.getAddressBooks(accountId).map { it.toStored(accountId) },
        )
    }

    private suspend fun refreshContacts(accountId: String, filter: ContactFilter?) {
        val queryFilter =
            filter?.let {
                ContactQueryFilter(
                    text = it.text,
                    inAddressBook = it.addressBookId,
                )
            }
        val ids = remote.queryContacts(queryFilter, accountId)
        val contacts =
            if (ids.isEmpty()) {
                emptyList()
            } else {
                remote.getContacts(ids, accountId).map { it.toStoredContact(accountId) }
            }
        storage.replaceContacts(accountId, contacts)
    }
}
