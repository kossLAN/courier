package dev.kosslan.mail.core.data.session

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.auth.AccountAuthentication
import dev.kosslan.mail.core.data.auth.AccountCredentials
import dev.kosslan.mail.core.data.auth.CredentialStore
import dev.kosslan.mail.core.data.mail.MailRemoteDataSource
import dev.kosslan.mail.core.database.AccountMailStore
import dev.kosslan.mail.core.database.AccountMailStoreFactory
import dev.kosslan.mail.core.database.StoredAddressBook
import dev.kosslan.mail.core.database.StoredCalendar
import dev.kosslan.mail.core.database.StoredCalendarEvent
import dev.kosslan.mail.core.database.StoredContactCard
import dev.kosslan.mail.core.database.StoredDraft
import dev.kosslan.mail.core.database.StoredEmail
import dev.kosslan.mail.core.database.StoredEmailBody
import dev.kosslan.mail.core.database.StoredEmailMutationSnapshot
import dev.kosslan.mail.core.database.StoredEmailPage
import dev.kosslan.mail.core.database.StoredEmailTemplate
import dev.kosslan.mail.core.database.StoredFileNode
import dev.kosslan.mail.core.database.StoredFileQuota
import dev.kosslan.mail.core.database.StoredIdentity
import dev.kosslan.mail.core.database.StoredMailbox
import dev.kosslan.mail.core.database.StoredOutboxOperation
import dev.kosslan.mail.core.database.StoredThread
import dev.kosslan.mail.core.datastore.AccountRegistryStorage
import dev.kosslan.mail.core.jmap.AuthenticationException
import dev.kosslan.mail.core.jmap.EmailDeltaResult
import dev.kosslan.mail.core.jmap.EmailDto
import dev.kosslan.mail.core.jmap.EmailGetResult
import dev.kosslan.mail.core.jmap.EmailQueryOptions
import dev.kosslan.mail.core.jmap.EmailQueryResult
import dev.kosslan.mail.core.jmap.MailboxDeltaResult
import dev.kosslan.mail.core.jmap.MailboxGetResult
import dev.kosslan.mail.core.jmap.ThreadDto
import dev.kosslan.mail.core.model.AccountFeatureAvailability
import dev.kosslan.mail.core.model.AccountRegistryState
import dev.kosslan.mail.core.model.AccountSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DefaultAccountSessionManagerTest {
    @Test
    fun `session feature availability mirrors advertised capabilities`() {
        val expected =
            AccountFeatureAvailability(
                calendars = true,
                contacts = true,
                files = false,
                filters = true,
                accountSecurity = true,
            )
        val client =
            FakeSessionClient(
                currentCredentials = credentials(),
                connectionError = null,
                features = expected,
            )

        assertEquals(expected, client.featureAvailability())
    }

    @Test
    fun `restores every registered session from encrypted credentials after process death`() =
        runTest {
            val credentials = credentials()
            val credentialStore = FakeCredentialStore(credentials)
            val registry = FakeAccountRegistry(accountSummary(credentials))
            val clients = FakeSessionClientFactory()
            val manager = manager(credentialStore, registry, clients)

            assertEquals(AppResult.Success(Unit), manager.restore())

            assertEquals(1, clients.createdClients.size)
            assertEquals(
                AccountSessionStatus.CONNECTED,
                manager.sessions.value.getValue(credentials.accountId).status,
            )
            assertTrue(registry.current().accounts.single().isConnected)
        }

    @Test
    fun `repeated restore reuses an already connected account session`() = runTest {
        val credentials = credentials()
        val clients = FakeSessionClientFactory()
        val manager =
            manager(
                FakeCredentialStore(credentials),
                FakeAccountRegistry(accountSummary(credentials)),
                clients,
            )

        manager.restore()
        manager.restore()

        assertEquals(1, clients.createdClients.size)
        assertFalse(clients.createdClients.single().closed)
    }

    @Test
    fun `successful connection persists credentials and registers the account`() = runTest {
        val credentialStore = FakeCredentialStore()
        val registry = FakeAccountRegistry()
        val manager = manager(credentialStore, registry, FakeSessionClientFactory())
        val credentials = credentials()

        val result = manager.connect(credentials)

        val account = assertInstanceOf(AppResult.Success::class.java, result).value
        assertEquals(credentials.accountId, (account as AccountSummary).id)
        assertEquals(credentials, credentialStore.values[credentials.accountId])
        assertEquals(credentials.accountId, registry.current().activeAccountId)
        assertEquals(
            AccountSessionStatus.CONNECTED,
            manager.sessions.value[credentials.accountId]?.status,
        )
    }

    @Test
    fun `authentication failure is mapped and does not persist the account`() = runTest {
        val credentialStore = FakeCredentialStore()
        val registry = FakeAccountRegistry()
        val clients =
            FakeSessionClientFactory(
                connectionError = AuthenticationException("Invalid credentials"),
            )
        val manager = manager(credentialStore, registry, clients)

        val result = manager.connect(credentials())

        val failure = assertInstanceOf(AppResult.Failure::class.java, result)
        assertInstanceOf(AppError.Authentication::class.java, failure.error)
        assertTrue(credentialStore.values.isEmpty())
        assertTrue(registry.current().accounts.isEmpty())
    }

    @Test
    fun `missing credentials mark a restored registry entry as failed`() = runTest {
        val registry = FakeAccountRegistry(accountSummary(credentials()))
        val manager = manager(FakeCredentialStore(), registry, FakeSessionClientFactory())

        manager.restore()

        val session = manager.sessions.value.getValue(credentials().accountId)
        assertEquals(AccountSessionStatus.ERROR, session.status)
        assertInstanceOf(AppError.Authentication::class.java, session.error)
        assertTrue(registry.current().accounts.single().hasError)
        assertFalse(registry.current().accounts.single().isConnected)
    }

    @Test
    fun `removing an account closes its session and deletes credentials`() = runTest {
        val credentials = credentials()
        val credentialStore = FakeCredentialStore(credentials)
        val registry = FakeAccountRegistry(accountSummary(credentials))
        val clients = FakeSessionClientFactory()
        val manager = manager(credentialStore, registry, clients)
        manager.restore()

        assertEquals(AppResult.Success(Unit), manager.remove(credentials.accountId))

        assertTrue(clients.createdClients.single().closed)
        assertTrue(managerStores.lastStore.closed)
        assertEquals(listOf(credentials.accountId), managerStores.deletedAccountIds)
        assertFalse(credentialStore.values.containsKey(credentials.accountId))
        assertTrue(registry.current().accounts.isEmpty())
        assertFalse(manager.sessions.value.containsKey(credentials.accountId))
    }

    @Test
    fun `selecting a connected account persists the active account`() = runTest {
        val first = credentials("first@example.com")
        val second = credentials("second@example.com")
        val registry = FakeAccountRegistry(accountSummary(first), accountSummary(second))
        val manager =
            manager(
                FakeCredentialStore(first, second),
                registry,
                FakeSessionClientFactory(),
            )
        manager.restore()

        assertEquals(AppResult.Success(Unit), manager.selectAccount(second.accountId))

        assertEquals(second.accountId, manager.accounts.first().activeAccountId)
    }

    @Test
    fun `selecting a disconnected account is rejected`() = runTest {
        val manager =
            manager(FakeCredentialStore(), FakeAccountRegistry(), FakeSessionClientFactory())

        val result = manager.selectAccount("missing")

        val failure = assertInstanceOf(AppResult.Failure::class.java, result)
        assertInstanceOf(AppError.Authentication::class.java, failure.error)
    }

    @Test
    fun `failed cache deletion keeps account metadata and credentials for retry`() = runTest {
        val credentials = credentials()
        val credentialStore = FakeCredentialStore(credentials)
        val registry = FakeAccountRegistry(accountSummary(credentials))
        val manager = manager(credentialStore, registry, FakeSessionClientFactory())
        manager.restore()
        managerStores.deleteSucceeds = false

        val result = manager.remove(credentials.accountId)

        val failure = assertInstanceOf(AppResult.Failure::class.java, result)
        assertInstanceOf(AppError.Storage::class.java, failure.error)
        assertTrue(credentialStore.values.containsKey(credentials.accountId))
        assertEquals(credentials.accountId, registry.current().accounts.single().id)
        assertEquals(
            AccountSessionStatus.ERROR,
            manager.sessions.value[credentials.accountId]?.status,
        )
    }

    private fun manager(
        credentialStore: CredentialStore,
        registry: AccountRegistryStorage,
        clients: SessionClientFactory,
    ): DefaultAccountSessionManager {
        managerStores = FakeAccountMailStoreFactory()
        return DefaultAccountSessionManager(
            credentialStore = credentialStore,
            accountRegistry = registry,
            clientFactory = clients,
            mailStoreFactory = managerStores,
            accountDispatcher = Dispatchers.Unconfined,
        )
    }

    private fun credentials(username: String = "person@example.com"): AccountCredentials =
        AccountCredentials.create(
            serverUrl = "https://mail.example.com",
            username = username,
            authentication = AccountAuthentication.Password("secret"),
        )

    private fun accountSummary(credentials: AccountCredentials): AccountSummary = AccountSummary(
        id = credentials.accountId,
        serverUrl = credentials.serverUrl,
        username = credentials.username,
        displayName = "Person",
        email = credentials.username,
        lastLoginAtEpochMillis = 1L,
        isConnected = false,
        hasError = false,
    )

    private class FakeCredentialStore(vararg initialCredentials: AccountCredentials) :
        CredentialStore {
        val values = initialCredentials.associateByTo(mutableMapOf()) { it.accountId }

        override suspend fun save(credentials: AccountCredentials): AppResult<Unit> {
            values[credentials.accountId] = credentials
            return AppResult.Success(Unit)
        }

        override suspend fun load(accountId: String): AppResult<AccountCredentials?> =
            AppResult.Success(values[accountId])

        override suspend fun remove(accountId: String): AppResult<Unit> {
            values.remove(accountId)
            return AppResult.Success(Unit)
        }
    }

    private class FakeAccountRegistry(vararg initialAccounts: AccountSummary) :
        AccountRegistryStorage {
        private val mutableState =
            MutableStateFlow(
                AccountRegistryState(
                    accounts = initialAccounts.toList(),
                    activeAccountId = initialAccounts.firstOrNull()?.id,
                    defaultAccountId = initialAccounts.firstOrNull()?.id,
                ),
            )
        override val state: Flow<AccountRegistryState> = mutableState

        fun current(): AccountRegistryState = mutableState.value

        override suspend fun add(account: AccountSummary): AppResult<String> {
            val existing = mutableState.value.accounts.filterNot { it.id == account.id }
            val isFirst = existing.isEmpty()
            mutableState.value =
                mutableState.value.copy(
                    accounts = existing + account.copy(isDefault = isFirst),
                    activeAccountId = mutableState.value.activeAccountId ?: account.id,
                    defaultAccountId =
                        if (isFirst) account.id else mutableState.value.defaultAccountId,
                )
            return AppResult.Success(account.id)
        }

        override suspend fun remove(accountId: String): AppResult<Unit> {
            val remaining = mutableState.value.accounts.filterNot { it.id == accountId }
            mutableState.value =
                AccountRegistryState(
                    accounts = remaining,
                    activeAccountId = remaining.firstOrNull()?.id,
                    defaultAccountId = remaining.firstOrNull()?.id,
                )
            return AppResult.Success(Unit)
        }

        override suspend fun setActive(accountId: String): AppResult<Unit> {
            mutableState.value = mutableState.value.copy(activeAccountId = accountId)
            return AppResult.Success(Unit)
        }

        override suspend fun setDefault(accountId: String): AppResult<Unit> {
            mutableState.value = mutableState.value.copy(defaultAccountId = accountId)
            return AppResult.Success(Unit)
        }

        override suspend fun updateConnection(
            accountId: String,
            isConnected: Boolean,
            errorMessage: String?,
        ): AppResult<Unit> {
            mutableState.value =
                mutableState.value.copy(
                    accounts =
                        mutableState.value.accounts.map {
                            if (it.id == accountId) {
                                it.copy(
                                    isConnected = isConnected,
                                    hasError = errorMessage != null,
                                    errorMessage = errorMessage,
                                )
                            } else {
                                it
                            }
                        },
                )
            return AppResult.Success(Unit)
        }
    }

    private class FakeSessionClientFactory(private val connectionError: Exception? = null) :
        SessionClientFactory {
        val createdClients = mutableListOf<FakeSessionClient>()

        override fun create(credentials: AccountCredentials): SessionClient =
            FakeSessionClient(credentials, connectionError).also(createdClients::add)
    }

    private class FakeSessionClient(
        override val currentCredentials: AccountCredentials,
        private val connectionError: Exception?,
        private val features: AccountFeatureAvailability = AccountFeatureAvailability(),
    ) : SessionClient {
        var closed = false

        override val mailRemoteDataSource: MailRemoteDataSource = EmptyMailRemoteDataSource

        override val supportsCalendars: Boolean
            get() = features.calendars

        override val supportsContacts: Boolean
            get() = features.contacts

        override val supportsFiles: Boolean
            get() = features.files

        override val supportsFilters: Boolean
            get() = features.filters

        override val supportsAccountSecurity: Boolean
            get() = features.accountSecurity

        override suspend fun connect(): ConnectedAccount {
            connectionError?.let { throw it }
            return ConnectedAccount(
                displayName = "Person",
                email = currentCredentials.username,
            )
        }

        override fun close() {
            closed = true
        }
    }

    private lateinit var managerStores: FakeAccountMailStoreFactory
}

private object EmptyMailRemoteDataSource : MailRemoteDataSource {
    override suspend fun getMailboxes(): MailboxGetResult = MailboxGetResult(emptyList(), "")

    override suspend fun syncMailboxDeltas(sinceState: String): MailboxDeltaResult? = null

    override suspend fun queryEmails(
        mailboxId: String,
        options: EmailQueryOptions,
    ): EmailQueryResult = EmailQueryResult(emptyList(), 0, "", true)

    override suspend fun getEmails(ids: List<String>): EmailGetResult =
        EmailGetResult(emptyList(), "")

    override suspend fun syncEmailDeltas(
        mailboxId: String,
        sinceQueryState: String,
        sinceEmailState: String?,
    ): EmailDeltaResult? = null

    override suspend fun setKeywords(emailId: String, keywords: Set<String>) = Unit

    override suspend fun setMailboxes(emailId: String, mailboxIds: Set<String>) = Unit

    override suspend fun destroyEmail(emailId: String) = Unit

    override suspend fun getFullEmail(id: String): EmailDto = error("Not used")

    override suspend fun getThread(threadId: String): ThreadDto = error("Not used")

    override suspend fun downloadBlob(blobId: String, name: String, type: String): ByteArray =
        error("Not used")
}

private class FakeAccountMailStoreFactory : AccountMailStoreFactory {
    val deletedAccountIds = mutableListOf<String>()
    lateinit var lastStore: NoOpAccountMailStore
    var deleteSucceeds: Boolean = true

    override fun open(accountId: String): AccountMailStore =
        NoOpAccountMailStore().also { lastStore = it }

    override fun delete(accountId: String): Boolean {
        deletedAccountIds += accountId
        return deleteSucceeds
    }
}

private class NoOpAccountMailStore : AccountMailStore {
    var closed: Boolean = false

    override fun observeMailboxes(): Flow<List<StoredMailbox>> = MutableStateFlow(emptyList())

    override suspend fun replaceMailboxes(mailboxes: List<StoredMailbox>) = Unit

    override fun observeEmailPage(mailboxId: String): Flow<StoredEmailPage> =
        MutableStateFlow(StoredEmailPage(emptyList(), "", 0))

    override suspend fun replaceEmailPage(
        mailboxId: String,
        position: Int,
        emails: List<StoredEmail>,
        queryState: String,
        total: Int,
    ) = Unit

    override suspend fun email(id: String): StoredEmail? = null

    override suspend fun emailMutationSnapshot(emailId: String): StoredEmailMutationSnapshot? = null

    override suspend fun restoreEmailMutation(snapshot: StoredEmailMutationSnapshot) = Unit

    override suspend fun upsertEmailBody(body: StoredEmailBody) = Unit

    override suspend fun emailBody(emailId: String): StoredEmailBody? = null

    override suspend fun upsertThread(thread: StoredThread) = Unit

    override suspend fun thread(id: String): StoredThread? = null

    override suspend fun updateEmailKeywords(emailId: String, keywords: Set<String>) = Unit

    override suspend fun updateEmailMailboxes(emailId: String, mailboxIds: Set<String>) = Unit

    override suspend fun destroyEmail(emailId: String) = Unit

    override suspend fun syncState(collection: String): String? = null

    override suspend fun setSyncState(collection: String, state: String) = Unit

    override suspend fun outboxOperations(): List<StoredOutboxOperation> = emptyList()

    override suspend fun replaceOutboxOperations(operations: List<StoredOutboxOperation>) = Unit

    override fun observeOutboxCount(): Flow<Int> = MutableStateFlow(0)

    override fun observeDrafts(): Flow<List<StoredDraft>> = MutableStateFlow(emptyList())

    override suspend fun draft(id: String): StoredDraft? = null

    override suspend fun pendingDrafts(): List<StoredDraft> = emptyList()

    override suspend fun upsertDraft(draft: StoredDraft) = Unit

    override suspend fun deleteDraft(id: String) = Unit

    override fun observeIdentities(): Flow<List<StoredIdentity>> = MutableStateFlow(emptyList())

    override suspend fun replaceIdentities(identities: List<StoredIdentity>) = Unit

    override fun observeEmailTemplates(): Flow<List<StoredEmailTemplate>> =
        MutableStateFlow(emptyList())

    override suspend fun upsertEmailTemplate(template: StoredEmailTemplate) = Unit

    override suspend fun deleteEmailTemplate(id: String) = Unit

    override suspend fun markEmailNotified(emailId: String, notifiedAtEpochMillis: Long): Boolean =
        true

    override suspend fun pruneNotifiedEmails(beforeEpochMillis: Long) = Unit

    override fun observeCalendars(): Flow<List<StoredCalendar>> = MutableStateFlow(emptyList())

    override suspend fun replaceCalendars(accountId: String, calendars: List<StoredCalendar>) = Unit

    override fun observeCalendarEvents(): Flow<List<StoredCalendarEvent>> =
        MutableStateFlow(emptyList())

    override suspend fun calendarEvent(accountId: String, id: String): StoredCalendarEvent? = null

    override suspend fun replaceCalendarEvents(
        accountId: String,
        events: List<StoredCalendarEvent>,
    ) = Unit

    override suspend fun upsertCalendarEvent(event: StoredCalendarEvent) = Unit

    override suspend fun deleteCalendarEvent(accountId: String, id: String) = Unit

    override fun observeContactCards(): Flow<List<StoredContactCard>> =
        MutableStateFlow(emptyList())

    override fun observeAddressBooks(): Flow<List<StoredAddressBook>> =
        MutableStateFlow(emptyList())

    override suspend fun replaceAddressBooks(
        accountId: String,
        addressBooks: List<StoredAddressBook>,
    ) = Unit

    override suspend fun replaceContactCards(accountId: String, cards: List<StoredContactCard>) =
        Unit

    override suspend fun upsertContactCard(card: StoredContactCard) = Unit

    override suspend fun deleteContactCards(accountId: String, ids: Set<String>) = Unit

    override fun observeFileNodes(): Flow<List<StoredFileNode>> = MutableStateFlow(emptyList())

    override suspend fun replaceFileNodes(nodes: List<StoredFileNode>) = Unit

    override suspend fun upsertFileNode(node: StoredFileNode) = Unit

    override suspend fun deleteFileNodes(accountId: String, ids: Set<String>) = Unit

    override fun observeFileQuotas(): Flow<List<StoredFileQuota>> = MutableStateFlow(emptyList())

    override suspend fun replaceFileQuotas(accountId: String, quotas: List<StoredFileQuota>) = Unit

    override fun close() {
        closed = true
    }
}
