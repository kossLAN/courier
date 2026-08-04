package dev.kosslan.mail.feature.mail

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.auth.AccountCredentials
import dev.kosslan.mail.core.data.compose.ComposeRepositories
import dev.kosslan.mail.core.data.compose.ComposeRepository
import dev.kosslan.mail.core.data.compose.IdentityRepository
import dev.kosslan.mail.core.data.compose.TemplateRepository
import dev.kosslan.mail.core.data.contact.ContactFilter
import dev.kosslan.mail.core.data.contact.ContactRepository
import dev.kosslan.mail.core.data.mail.DownloadedAttachment
import dev.kosslan.mail.core.data.mail.MailMutationResult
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
import dev.kosslan.mail.core.model.EmailAttachment
import dev.kosslan.mail.core.model.EmailBody
import dev.kosslan.mail.core.model.EmailKey
import dev.kosslan.mail.core.model.EmailPage
import dev.kosslan.mail.core.model.EmailSummary
import dev.kosslan.mail.core.model.EmailTemplate
import dev.kosslan.mail.core.model.EmailThread
import dev.kosslan.mail.core.model.MailDraft
import dev.kosslan.mail.core.model.MailIdentity
import dev.kosslan.mail.core.model.Mailbox
import dev.kosslan.mail.core.model.MailboxRights
import dev.kosslan.mail.core.model.ScheduledMessage
import dev.kosslan.mail.core.model.SendReceipt
import dev.kosslan.mail.core.model.ThreadKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

internal class FakeComposeRepository(scheduled: List<ScheduledMessage> = emptyList()) :
    ComposeRepository {
    private val drafts = MutableStateFlow(emptyList<MailDraft>())
    private val scheduledMessages = scheduled.toMutableList()
    var failSaves: Boolean = false
    var queuedSendCount: Int = 0
    val canceledSubmissions = mutableListOf<String>()
    val syncedDrafts = mutableListOf<Pair<String, String>>()

    override fun observeDrafts(): Flow<List<MailDraft>> = drafts

    override suspend fun draft(id: String): MailDraft? = drafts.value.firstOrNull { it.id == id }

    override suspend fun saveDraft(draft: MailDraft): AppResult<Unit> {
        if (failSaves) return AppResult.Failure(AppError.Storage("save failed"))
        drafts.value = drafts.value.filterNot { it.id == draft.id } + draft
        return AppResult.Success(Unit)
    }

    override suspend fun deleteDraft(id: String): AppResult<Unit> {
        drafts.value = drafts.value.filterNot { it.id == id }
        return AppResult.Success(Unit)
    }

    override suspend fun syncDraftToServer(
        draftId: String,
        draftMailboxId: String,
    ): AppResult<Unit> {
        syncedDrafts += draftId to draftMailboxId
        drafts.value = drafts.value.filterNot { it.id == draftId }
        return AppResult.Success(Unit)
    }

    override suspend fun sendDraft(
        draftId: String,
        sentMailboxId: String,
        holdForSeconds: Double?,
    ): AppResult<SendReceipt> =
        AppResult.Success(SendReceipt(holdForSeconds != null, null, "email-1", "submission-1"))

    override suspend fun queueUndoSend(
        draftId: String,
        sentMailboxId: String,
        delaySeconds: Long,
    ): AppResult<Unit> {
        queuedSendCount += 1
        return AppResult.Success(Unit)
    }

    override suspend fun cancelUndoSend(draftId: String): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun sendPendingDraft(
        draftId: String,
        sentMailboxId: String,
    ): AppResult<SendReceipt> =
        AppResult.Success(SendReceipt(false, null, "email-1", "submission-1"))

    override suspend fun scheduledMessages(): AppResult<List<ScheduledMessage>> =
        AppResult.Success(scheduledMessages.toList())

    override suspend fun cancelScheduled(submissionId: String): AppResult<Unit> {
        canceledSubmissions += submissionId
        scheduledMessages.removeAll { it.submissionId == submissionId }
        return AppResult.Success(Unit)
    }
}

internal class FakeComposeSessionManager(
    drafts: ComposeRepository,
    private val contacts: ContactRepository? = null,
) : AccountSessionManager {
    override val sessions: StateFlow<Map<String, AccountSessionState>> =
        MutableStateFlow(emptyMap())
    private val repositories =
        ComposeRepositories(
            drafts = drafts,
            identities = FakeIdentityRepository(),
            templates = FakeTemplateRepository(),
        )
    val mail = FakeMailRepository()

    override suspend fun connect(credentials: AccountCredentials): AppResult<AccountSummary> =
        error("Not used")

    override suspend fun restore(): AppResult<Unit> = error("Not used")

    override suspend fun remove(accountId: String): AppResult<Unit> = error("Not used")

    override fun mailRepository(accountId: String): MailRepository? = mail

    override fun contactRepository(accountId: String): ContactRepository? = contacts

    override fun composeRepositories(accountId: String): ComposeRepositories = repositories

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

internal class FakeComposeContactRepository(private val suggestions: List<ContactSuggestion>) :
    ContactRepository {
    var lastAutocompleteQuery: String? = null

    override fun observeAddressBooks(): Flow<List<AddressBook>> = MutableStateFlow(emptyList())

    override fun observeContacts(): Flow<List<Contact>> = MutableStateFlow(emptyList())

    override fun autocomplete(query: String, limit: Int): Flow<List<ContactSuggestion>> {
        lastAutocompleteQuery = query
        return MutableStateFlow(suggestions.take(limit))
    }

    override suspend fun refresh(filter: ContactFilter?): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun createContact(
        draft: ContactDraft,
        addressBook: AddressBookKey,
    ): AppResult<Contact> = error("Not used")

    override suspend fun updateContact(
        contact: ContactKey,
        draft: ContactDraft,
        addressBook: AddressBookKey,
    ): AppResult<Unit> = error("Not used")

    override suspend fun deleteContacts(contacts: List<ContactKey>): AppResult<Unit> =
        error("Not used")

    override suspend fun importVCard(value: String, addressBook: AddressBookKey): AppResult<Int> =
        error("Not used")

    override suspend fun exportVCard(contactIds: Set<String>): AppResult<String> = error("Not used")

    override suspend fun createAddressBook(name: String): AppResult<AddressBook> = error("Not used")

    override suspend fun renameAddressBook(
        addressBook: AddressBookKey,
        name: String,
    ): AppResult<Unit> = error("Not used")

    override suspend fun deleteAddressBook(addressBook: AddressBookKey): AppResult<Unit> =
        error("Not used")
}

private class FakeIdentityRepository : IdentityRepository {
    override val identities: Flow<List<MailIdentity>> =
        MutableStateFlow(
            listOf(
                MailIdentity(
                    id = "identity-1",
                    name = "Alice",
                    email = "alice@example.com",
                ),
            ),
        )

    override suspend fun refresh(): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun create(identity: MailIdentity): AppResult<MailIdentity> =
        AppResult.Success(identity)

    override suspend fun update(identity: MailIdentity): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun delete(id: String): AppResult<Unit> = AppResult.Success(Unit)
}

private class FakeTemplateRepository : TemplateRepository {
    override val templates: Flow<List<EmailTemplate>> = MutableStateFlow(emptyList())

    override suspend fun save(template: EmailTemplate): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun delete(id: String): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun exportJson(): AppResult<String> = AppResult.Success("{}")

    override suspend fun importJson(value: String): AppResult<Int> = AppResult.Success(0)
}

internal class FakeMailRepository : MailRepository {
    var bodies: Map<String, EmailBody> = emptyMap()

    override fun observeMailboxes(): Flow<List<Mailbox>> = MutableStateFlow(
        listOf(
            Mailbox(
                id = "sent",
                name = "Sent",
                parentId = null,
                role = "sent",
                sortOrder = 0,
                totalEmails = 0,
                unreadEmails = 0,
                totalThreads = 0,
                unreadThreads = 0,
                myRights = MailboxRights(),
                isSubscribed = true,
            ),
            Mailbox(
                id = "drafts",
                name = "Drafts",
                parentId = null,
                role = "drafts",
                sortOrder = 1,
                totalEmails = 0,
                unreadEmails = 0,
                totalThreads = 0,
                unreadThreads = 0,
                myRights = MailboxRights(),
                isSubscribed = true,
            ),
        ),
    )

    override suspend fun refreshMailboxes(): AppResult<Unit> = AppResult.Success(Unit)

    override fun observeEmails(mailboxId: String): Flow<EmailPage> =
        MutableStateFlow(EmailPage(emptyList(), "", 0))

    override suspend fun refreshEmails(
        mailboxId: String,
        position: Int,
        limit: Int,
    ): AppResult<Unit> = AppResult.Success(Unit)

    override fun observePendingMutationCount(): Flow<Int> = MutableStateFlow(0)

    override fun observeIsOnline(): Flow<Boolean> = MutableStateFlow(true)

    override suspend fun setSeen(email: EmailKey, seen: Boolean): AppResult<MailMutationResult> =
        mutationResult()

    override suspend fun setFlagged(
        email: EmailKey,
        flagged: Boolean,
    ): AppResult<MailMutationResult> = mutationResult()

    override suspend fun moveEmail(
        email: EmailKey,
        targetMailboxIds: Set<String>,
    ): AppResult<MailMutationResult> = mutationResult()

    override suspend fun moveToJunk(email: EmailKey): AppResult<MailMutationResult> =
        mutationResult()

    override suspend fun destroyEmail(email: EmailKey): AppResult<MailMutationResult> =
        mutationResult()

    override suspend fun undoLastMove(): AppResult<MailMutationResult> = mutationResult()

    override suspend fun flushPendingMutations(): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun emailBody(email: EmailKey): AppResult<EmailBody> = bodies[email.id]
        ?.let { AppResult.Success(it) }
        ?: AppResult.Failure(AppError.Protocol("Email ${email.id} is not cached"))

    override suspend fun thread(thread: ThreadKey): AppResult<EmailThread> = error("Not used")

    override suspend fun downloadAttachment(
        attachment: EmailAttachment,
    ): AppResult<DownloadedAttachment> = error("Not used")

    private fun mutationResult(): AppResult<MailMutationResult> =
        AppResult.Success(MailMutationResult(queued = false))
}
