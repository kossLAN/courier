package dev.kosslan.mail.feature.contacts

import dev.kosslan.mail.core.model.AddressBook
import dev.kosslan.mail.core.model.AddressBookKey
import dev.kosslan.mail.core.model.Contact
import dev.kosslan.mail.core.model.ContactDraft
import dev.kosslan.mail.core.model.ContactKey

internal data class ContactsUiState(
    val accountId: String? = null,
    val addressBooks: List<AddressBook> = emptyList(),
    val contacts: List<Contact> = emptyList(),
    val query: String = "",
    val selectedAddressBook: AddressBookKey? = null,
    val groupsOnly: Boolean = false,
    val editor: ContactEditorState? = null,
    val showAddressBooks: Boolean = false,
    val isRefreshing: Boolean = false,
    val error: ContactsError? = null,
) {
    val visibleContacts: List<Contact>
        get() {
            val needle = query.trim().lowercase()
            return contacts.filter { contact ->
                (!groupsOnly || contact.isGroup) &&
                    (
                        selectedAddressBook == null ||
                            (
                                contact.key.accountId == selectedAddressBook.accountId &&
                                    selectedAddressBook.id in contact.addressBookIds
                                )
                        ) &&
                    (
                        needle.isEmpty() ||
                            contact.displayName.lowercase().contains(needle) ||
                            contact.emails.any { it.address.lowercase().contains(needle) } ||
                            contact.phones.any { it.number.lowercase().contains(needle) }
                        )
            }
        }
}

internal data class ContactEditorState(
    val contactKey: ContactKey? = null,
    val addressBook: AddressBookKey,
    val draft: ContactDraft,
    val isSaving: Boolean = false,
)

internal enum class ContactsError {
    UNSUPPORTED,
    NO_ADDRESS_BOOK,
    INVALID_CONTACT,
    IMPORT,
    NETWORK,
    SERVER,
    STORAGE,
}

internal sealed interface ContactsAction {
    data class AccountChanged(val accountId: String) : ContactsAction

    data class SearchChanged(val value: String) : ContactsAction

    data class AddressBookSelected(val key: AddressBookKey?) : ContactsAction

    data class GroupsOnlyChanged(val value: Boolean) : ContactsAction

    data class ContactSelected(val contact: Contact) : ContactsAction

    data class EditorChanged(val draft: ContactDraft) : ContactsAction

    data class EditorAddressBookChanged(val key: AddressBookKey) : ContactsAction

    data class ImportSelected(val value: String) : ContactsAction

    data class CreateAddressBook(val name: String) : ContactsAction

    data class RenameAddressBook(val key: AddressBookKey, val name: String) : ContactsAction

    data class DeleteAddressBook(val key: AddressBookKey) : ContactsAction

    data object AddContact : ContactsAction

    data object SaveContact : ContactsAction

    data object DeleteContact : ContactsAction

    data object DismissEditor : ContactsAction

    data object Refresh : ContactsAction

    data object ImportRequested : ContactsAction

    data object ExportRequested : ContactsAction

    data object ToggleAddressBooks : ContactsAction

    data object DismissError : ContactsAction
}

internal sealed interface ContactsEffect {
    data object ChooseImport : ContactsEffect

    data class ExportReady(val content: String) : ContactsEffect
}
