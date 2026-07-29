package dev.kosslan.mail.feature.contacts

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.auth.AccountCredentials
import dev.kosslan.mail.core.data.contact.ContactFilter
import dev.kosslan.mail.core.data.contact.ContactRepository
import dev.kosslan.mail.core.data.mail.MailRepository
import dev.kosslan.mail.core.data.session.AccountSessionManager
import dev.kosslan.mail.core.data.session.AccountSessionState
import dev.kosslan.mail.core.model.AccountSummary
import dev.kosslan.mail.core.model.AddressBook
import dev.kosslan.mail.core.model.AddressBookKey
import dev.kosslan.mail.core.model.Contact
import dev.kosslan.mail.core.model.ContactDraft
import dev.kosslan.mail.core.model.ContactKey
import dev.kosslan.mail.core.model.ContactSuggestion
import dev.kosslan.mail.core.model.EmailSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

internal class FakeContactRepository : ContactRepository {
    val addressBooks = MutableStateFlow<List<AddressBook>>(emptyList())
    val contacts = MutableStateFlow<List<Contact>>(emptyList())
    var createdDraft: ContactDraft? = null
    var deletedContacts: List<ContactKey> = emptyList()
    var refreshCalls: Int = 0

    override fun observeAddressBooks(): Flow<List<AddressBook>> = addressBooks

    override fun observeContacts(): Flow<List<Contact>> = contacts

    override fun autocomplete(query: String, limit: Int): Flow<List<ContactSuggestion>> =
        MutableStateFlow(emptyList())

    override suspend fun refresh(filter: ContactFilter?): AppResult<Unit> {
        refreshCalls += 1
        return AppResult.Success(Unit)
    }

    override suspend fun createContact(
        draft: ContactDraft,
        addressBook: AddressBookKey,
    ): AppResult<Contact> {
        createdDraft = draft
        val created =
            Contact(
                key = ContactKey(addressBook.accountId, "created"),
                displayName = draft.displayName,
                kind = draft.kind,
                emails = draft.emails,
                memberIds = draft.memberIds,
                addressBookIds = setOf(addressBook.id),
            )
        contacts.value += created
        return AppResult.Success(created)
    }

    override suspend fun updateContact(
        contact: ContactKey,
        draft: ContactDraft,
        addressBook: AddressBookKey,
    ): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun deleteContacts(contacts: List<ContactKey>): AppResult<Unit> {
        deletedContacts = contacts
        this.contacts.value = this.contacts.value.filterNot { it.key in contacts }
        return AppResult.Success(Unit)
    }

    override suspend fun importVCard(value: String, addressBook: AddressBookKey): AppResult<Int> =
        AppResult.Success(1)

    override suspend fun exportVCard(contactIds: Set<String>): AppResult<String> =
        AppResult.Success("BEGIN:VCARD\r\nEND:VCARD")

    override suspend fun createAddressBook(name: String): AppResult<AddressBook> =
        AppResult.Success(AddressBook(AddressBookKey("acc-1", "new"), name))

    override suspend fun renameAddressBook(
        addressBook: AddressBookKey,
        name: String,
    ): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun deleteAddressBook(addressBook: AddressBookKey): AppResult<Unit> =
        AppResult.Success(Unit)
}

internal class FakeContactSessionManager(private val contacts: ContactRepository?) :
    AccountSessionManager {
    override val sessions: StateFlow<Map<String, AccountSessionState>> =
        MutableStateFlow(emptyMap())

    override suspend fun connect(credentials: AccountCredentials): AppResult<AccountSummary> =
        error("Not used")

    override suspend fun restore(): AppResult<Unit> = error("Not used")

    override suspend fun remove(accountId: String): AppResult<Unit> = error("Not used")

    override fun mailRepository(accountId: String): MailRepository? = null

    override fun contactRepository(accountId: String): ContactRepository? = contacts

    override suspend fun sync(accountId: String): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun syncConnected(): Map<String, AppResult<Unit>> = emptyMap()

    override suspend fun flushPendingMutations(): Map<String, AppResult<Unit>> = emptyMap()

    override suspend fun registerPushAccounts(
        fcmToken: String,
        relayBaseUrl: String,
    ): List<AppResult<Unit>> = emptyList()

    override suspend fun renewPushAccounts(): List<AppResult<Unit>> = emptyList()

    override suspend fun accountIdForPush(deviceClientId: String): AppResult<String?> =
        AppResult.Success(null)

    override suspend fun fetchNewMailNotifications(
        accountId: String,
    ): AppResult<List<EmailSummary>> = AppResult.Success(emptyList())

    override fun closeAll() = Unit
}
