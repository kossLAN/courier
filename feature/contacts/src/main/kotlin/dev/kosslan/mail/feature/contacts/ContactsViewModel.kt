package dev.kosslan.mail.feature.contacts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.contact.ContactRepository
import dev.kosslan.mail.core.data.session.AccountSessionManager
import dev.kosslan.mail.core.model.Contact
import dev.kosslan.mail.core.model.ContactDraft
import dev.kosslan.mail.core.model.toDraft
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Retains contacts UI state and observes one account's offline cache. */
@HiltViewModel
@Suppress("TooManyFunctions") // Screen actions stay explicit while repository work remains split.
public class ContactsViewModel @Inject internal constructor(
    private val accountSessionManager: AccountSessionManager,
) : ViewModel() {
    private val mutableState = MutableStateFlow(ContactsUiState())
    private val effectChannel = Channel<ContactsEffect>(Channel.BUFFERED)
    private var repository: ContactRepository? = null
    private var addressBookJob: Job? = null
    private var contactsJob: Job? = null

    internal val state: StateFlow<ContactsUiState> = mutableState.asStateFlow()
    internal val effects: Flow<ContactsEffect> = effectChannel.receiveAsFlow()

    internal fun onAction(action: ContactsAction) {
        when (action) {
            is ContactsAction.AccountChanged,
            is ContactsAction.SearchChanged,
            is ContactsAction.AddressBookSelected,
            is ContactsAction.GroupsOnlyChanged,
            is ContactsAction.ContactSelected,
            is ContactsAction.EditorChanged,
            is ContactsAction.EditorAddressBookChanged,
            ContactsAction.AddContact,
            ContactsAction.DismissEditor,
            ContactsAction.ToggleAddressBooks,
            ContactsAction.DismissError,
            -> handleStateAction(action)

            else -> handleRepositoryAction(action)
        }
    }

    private fun handleStateAction(action: ContactsAction) {
        when (action) {
            is ContactsAction.AccountChanged -> selectAccount(action.accountId)

            is ContactsAction.SearchChanged -> mutableState.update { it.copy(query = action.value) }

            is ContactsAction.AddressBookSelected ->
                mutableState.update {
                    it.copy(selectedAddressBook = action.key, groupsOnly = false)
                }

            is ContactsAction.GroupsOnlyChanged ->
                mutableState.update {
                    it.copy(groupsOnly = action.value, selectedAddressBook = null)
                }

            is ContactsAction.ContactSelected -> edit(action.contact)

            is ContactsAction.EditorChanged ->
                mutableState.update { state ->
                    state.copy(editor = state.editor?.copy(draft = action.draft))
                }

            is ContactsAction.EditorAddressBookChanged ->
                mutableState.update { state ->
                    state.copy(editor = state.editor?.copy(addressBook = action.key))
                }

            ContactsAction.AddContact -> add()

            ContactsAction.DismissEditor -> mutableState.update { it.copy(editor = null) }

            ContactsAction.ToggleAddressBooks ->
                mutableState.update { it.copy(showAddressBooks = !it.showAddressBooks) }

            ContactsAction.DismissError -> mutableState.update { it.copy(error = null) }

            else -> Unit
        }
    }

    private fun handleRepositoryAction(action: ContactsAction) {
        when (action) {
            is ContactsAction.ImportSelected -> import(action.value)

            is ContactsAction.CreateAddressBook -> createAddressBook(action.name)

            is ContactsAction.RenameAddressBook ->
                renameAddressBook(action.key, action.name)

            is ContactsAction.DeleteAddressBook -> deleteAddressBook(action.key)

            ContactsAction.SaveContact -> save()

            ContactsAction.DeleteContact -> delete()

            ContactsAction.Refresh -> refresh()

            ContactsAction.ImportRequested -> effectChannel.trySend(ContactsEffect.ChooseImport)

            ContactsAction.ExportRequested -> export()

            else -> Unit
        }
    }

    private fun selectAccount(accountId: String) {
        if (state.value.accountId == accountId) return
        addressBookJob?.cancel()
        contactsJob?.cancel()
        repository = accountSessionManager.contactRepository(accountId)
        mutableState.value =
            ContactsUiState(
                accountId = accountId,
                error = if (repository == null) ContactsError.UNSUPPORTED else null,
            )
        observeCache()
        refresh()
    }

    private fun observeCache() {
        val active = repository ?: return
        addressBookJob =
            viewModelScope.launch {
                active.observeAddressBooks().collect { addressBooks ->
                    mutableState.update { state ->
                        state.copy(
                            addressBooks = addressBooks,
                            selectedAddressBook =
                                state.selectedAddressBook?.takeIf { selected ->
                                    addressBooks.any { it.key == selected }
                                },
                        )
                    }
                }
            }
        contactsJob =
            viewModelScope.launch {
                active.observeContacts().collect { contacts ->
                    mutableState.update { it.copy(contacts = contacts) }
                }
            }
    }

    private fun refresh() {
        val active = repository ?: return
        viewModelScope.launch {
            mutableState.update { it.copy(isRefreshing = true, error = null) }
            val result = active.refresh()
            mutableState.update {
                it.copy(
                    isRefreshing = false,
                    error = result.failureError(),
                )
            }
        }
    }

    private fun add() {
        val addressBook =
            state.value.selectedAddressBook
                ?: state.value.addressBooks.firstOrNull { it.isDefault && it.mayWrite }?.key
                ?: state.value.addressBooks.firstOrNull { it.mayWrite }?.key
        if (addressBook == null) {
            mutableState.update { it.copy(error = ContactsError.NO_ADDRESS_BOOK) }
            return
        }
        mutableState.update {
            it.copy(
                editor =
                    ContactEditorState(
                        addressBook = addressBook,
                        draft = ContactDraft(displayName = ""),
                    ),
            )
        }
    }

    private fun edit(contact: Contact) {
        val addressBook =
            contact.addressBookIds.firstOrNull()?.let { id ->
                state.value.addressBooks.firstOrNull {
                    it.key.accountId == contact.key.accountId && it.key.id == id
                }?.key
            }
                ?: state.value.addressBooks.firstOrNull {
                    it.key.accountId == contact.key.accountId
                }?.key
        if (addressBook == null) {
            mutableState.update { it.copy(error = ContactsError.NO_ADDRESS_BOOK) }
            return
        }
        mutableState.update {
            it.copy(
                editor =
                    ContactEditorState(
                        contactKey = contact.key,
                        addressBook = addressBook,
                        draft = contact.toDraft(),
                    ),
            )
        }
    }

    private fun save() {
        val active = repository
        val editor = state.value.editor
        if (active == null || editor == null) return
        if (editor.draft.displayName.isBlank() && editor.draft.emails.isEmpty()) {
            mutableState.update { it.copy(error = ContactsError.INVALID_CONTACT) }
            return
        }
        viewModelScope.launch {
            mutableState.update { it.copy(editor = editor.copy(isSaving = true), error = null) }
            val result =
                if (editor.contactKey == null) {
                    active.createContact(editor.draft, editor.addressBook)
                } else {
                    active.updateContact(editor.contactKey, editor.draft, editor.addressBook)
                }
            mutableState.update {
                it.copy(
                    editor =
                        if (result is AppResult.Success) {
                            null
                        } else {
                            editor.copy(isSaving = false)
                        },
                    error = result.failureError(),
                )
            }
        }
    }

    private fun delete() {
        val active = repository ?: return
        val contact = state.value.editor?.contactKey ?: return
        viewModelScope.launch {
            val result = active.deleteContacts(listOf(contact))
            mutableState.update {
                it.copy(
                    editor = if (result is AppResult.Success) null else it.editor,
                    error = result.failureError(),
                )
            }
        }
    }

    private fun import(value: String) {
        val active = repository ?: return
        val addressBook =
            state.value.selectedAddressBook
                ?: state.value.addressBooks.firstOrNull { it.mayWrite }?.key
        if (addressBook == null) {
            mutableState.update { it.copy(error = ContactsError.NO_ADDRESS_BOOK) }
            return
        }
        viewModelScope.launch {
            val result = active.importVCard(value, addressBook)
            mutableState.update {
                it.copy(error = result.failureError()?.let { ContactsError.IMPORT })
            }
        }
    }

    private fun export() {
        val active = repository ?: return
        viewModelScope.launch {
            when (val result = active.exportVCard()) {
                is AppResult.Success -> effectChannel.send(ContactsEffect.ExportReady(result.value))

                is AppResult.Failure ->
                    mutableState.update { it.copy(error = result.error.toContactsError()) }
            }
        }
    }

    private fun createAddressBook(name: String) {
        val active = repository ?: return
        viewModelScope.launch {
            val result = active.createAddressBook(name)
            mutableState.update { it.copy(error = result.failureError()) }
        }
    }

    private fun renameAddressBook(key: dev.kosslan.mail.core.model.AddressBookKey, name: String) {
        val active = repository ?: return
        viewModelScope.launch {
            val result = active.renameAddressBook(key, name)
            mutableState.update { it.copy(error = result.failureError()) }
        }
    }

    private fun deleteAddressBook(key: dev.kosslan.mail.core.model.AddressBookKey) {
        val active = repository ?: return
        viewModelScope.launch {
            val result = active.deleteAddressBook(key)
            mutableState.update { it.copy(error = result.failureError()) }
        }
    }
}

private fun AppResult<*>.failureError(): ContactsError? =
    (this as? AppResult.Failure)?.error?.toContactsError()

private fun AppError.toContactsError(): ContactsError = when (this) {
    is AppError.Network, is AppError.Offline -> ContactsError.NETWORK
    is AppError.Storage -> ContactsError.STORAGE
    else -> ContactsError.SERVER
}
