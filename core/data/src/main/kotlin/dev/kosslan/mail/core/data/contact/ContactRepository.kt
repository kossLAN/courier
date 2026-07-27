package dev.kosslan.mail.core.data.contact

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.model.AddressBook
import dev.kosslan.mail.core.model.AddressBookKey
import dev.kosslan.mail.core.model.Contact
import dev.kosslan.mail.core.model.ContactDraft
import dev.kosslan.mail.core.model.ContactKey
import dev.kosslan.mail.core.model.ContactSuggestion
import kotlinx.coroutines.flow.Flow

/** Feature-facing filters supported when refreshing contacts. */
public data class ContactFilter(
    /** Matches contact names, email addresses, and phone numbers. */
    val text: String? = null,
    /** Restricts results to one address book. */
    val addressBookId: String? = null,
)

/** Cache-first contacts data boundary exposed to feature modules. */
@Suppress("TooManyFunctions") // Cohesive feature-facing contacts capability boundary.
public interface ContactRepository {
    /** Observes cached address books in display order. */
    public fun observeAddressBooks(): Flow<List<AddressBook>>

    /** Observes cached contacts sorted locally by display name. */
    public fun observeContacts(): Flow<List<Contact>>

    /** Observes matching email recipients for compose autocomplete. */
    public fun autocomplete(query: String, limit: Int = 8): Flow<List<ContactSuggestion>>

    /** Refreshes address books and cards from primary and shared accounts. */
    public suspend fun refresh(filter: ContactFilter? = null): AppResult<Unit>

    /** Creates a contact or group in [addressBook]. */
    public suspend fun createContact(
        draft: ContactDraft,
        addressBook: AddressBookKey,
    ): AppResult<Contact>

    /** Replaces editable fields and address-book membership for [contact]. */
    public suspend fun updateContact(
        contact: ContactKey,
        draft: ContactDraft,
        addressBook: AddressBookKey,
    ): AppResult<Unit>

    /** Deletes contacts from each owning JMAP account. */
    public suspend fun deleteContacts(contacts: List<ContactKey>): AppResult<Unit>

    /** Imports vCard entries into [addressBook], skipping duplicate email addresses. */
    public suspend fun importVCard(value: String, addressBook: AddressBookKey): AppResult<Int>

    /** Exports cached cards identified by [contactIds], or all cards when empty. */
    public suspend fun exportVCard(contactIds: Set<String> = emptySet()): AppResult<String>

    /** Creates a new primary-account address book. */
    public suspend fun createAddressBook(name: String): AppResult<AddressBook>

    /** Renames [addressBook] on its owning account. */
    public suspend fun renameAddressBook(
        addressBook: AddressBookKey,
        name: String,
    ): AppResult<Unit>

    /** Permanently deletes [addressBook]. */
    public suspend fun deleteAddressBook(addressBook: AddressBookKey): AppResult<Unit>
}
