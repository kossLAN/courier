package dev.kosslan.mail.core.data.session

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.auth.AccountCredentials
import dev.kosslan.mail.core.data.auth.CredentialStore
import dev.kosslan.mail.core.data.calendar.CalendarRepository
import dev.kosslan.mail.core.data.calendar.UnifiedCalendarRepository
import dev.kosslan.mail.core.data.compose.ComposeRepositories
import dev.kosslan.mail.core.data.contact.ContactRepository
import dev.kosslan.mail.core.data.files.FileRepository
import dev.kosslan.mail.core.data.filter.FilterRepository
import dev.kosslan.mail.core.data.mail.MailRepository
import dev.kosslan.mail.core.data.mail.UnifiedInboxAggregator
import dev.kosslan.mail.core.data.mail.UnifiedInboxSource
import dev.kosslan.mail.core.data.push.PushRegistrationManager
import dev.kosslan.mail.core.data.security.AccountSecurityRepository
import dev.kosslan.mail.core.database.AccountMailStoreFactory
import dev.kosslan.mail.core.datastore.AccountRegistryStorage
import dev.kosslan.mail.core.jmap.AuthenticationException
import dev.kosslan.mail.core.model.AccountRegistryState
import dev.kosslan.mail.core.model.AccountSummary
import dev.kosslan.mail.core.model.EmailSummary
import dev.kosslan.mail.core.model.UnifiedEmailSummary
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Suppress("TooManyFunctions") // Owns active account lifecycles.
internal class DefaultAccountSessionManager(
    private val credentialStore: CredentialStore,
    private val accountRegistry: AccountRegistryStorage,
    private val clientFactory: SessionClientFactory,
    private val mailStoreFactory: AccountMailStoreFactory,
    private val accountDispatcher: CoroutineContext,
    private val runtime: SessionRuntimeDependencies = SessionRuntimeDependencies(),
) : AccountSessionManager {
    private val mutationMutex: Mutex = Mutex()
    private val activeSessions = mutableMapOf<String, ActiveAccountSession>()
    private val mutableSessions =
        MutableStateFlow<Map<String, AccountSessionState>>(emptyMap())
    private val unifiedSources = MutableStateFlow<List<UnifiedInboxSource>>(emptyList())
    private val unifiedInboxAggregator = UnifiedInboxAggregator(unifiedSources)
    private val calendarSources = MutableStateFlow<Map<String, CalendarRepository>>(emptyMap())
    private val unifiedCalendars = UnifiedCalendarRepository(calendarSources)
    private val activeSessionFactory = ActiveAccountSessionFactory(runtime)
    private val pushRegistrationManager =
        PushRegistrationManager(
            storage = runtime.pushRegistrationStorage,
            remoteForAccount = { accountId ->
                activeSessions[accountId]?.push?.remote
                    ?: throw AuthenticationException("Account session is not connected")
            },
            relay = runtime.pushRelay,
            clock = runtime.clock,
            deviceClientIdFactory = ::randomDeviceClientId,
        )

    override val sessions: StateFlow<Map<String, AccountSessionState>> =
        mutableSessions.asStateFlow()

    override val accounts: Flow<AccountRegistryState> = accountRegistry.state

    override suspend fun connect(credentials: AccountCredentials): AppResult<AccountSummary> =
        mutationMutex.withLock {
            val existing =
                accountRegistry.state
                    .first()
                    .accounts
                    .firstOrNull { it.id == credentials.accountId }
            establish(credentials, existing)
        }

    override suspend fun restore(): AppResult<Unit> = mutationMutex.withLock {
        accountRegistry.state
            .first()
            .accounts
            .filterNot { account -> activeSessions.containsKey(account.id) }
            .forEach { account -> restore(account) }
        AppResult.Success(Unit)
    }

    override suspend fun remove(accountId: String): AppResult<Unit> = mutationMutex.withLock {
        pushRegistrationManager.teardown(accountId)
        activeSessions.remove(accountId)?.close()
        mutableSessions.value -= accountId
        publishUnifiedSources()
        if (!mailStoreFactory.delete(accountId)) {
            val failure =
                AppResult.Failure(
                    AppError.Storage("Account cache could not be deleted"),
                )
            publishFailure(accountId, failure.error)
            return@withLock failure
        }
        val credentialResult = credentialStore.remove(accountId)
        if (credentialResult is AppResult.Failure) {
            publishFailure(accountId, credentialResult.error)
            return@withLock credentialResult
        }
        val registryResult = accountRegistry.remove(accountId)
        if (registryResult is AppResult.Failure) {
            publishFailure(accountId, registryResult.error)
            return@withLock registryResult
        }
        AppResult.Success(Unit)
    }

    override suspend fun selectAccount(accountId: String): AppResult<Unit> =
        mutationMutex.withLock {
            if (activeSessions.containsKey(accountId)) {
                accountRegistry.setActive(accountId)
            } else {
                AppResult.Failure(
                    AppError.Authentication("Account session is not connected"),
                )
            }
        }

    override fun mailRepository(accountId: String): MailRepository? =
        activeSessions[accountId]?.repositories?.mail

    override fun calendarRepository(accountId: String): CalendarRepository? =
        activeSessions[accountId]?.repositories?.calendar

    override fun unifiedCalendarRepository(): CalendarRepository = unifiedCalendars

    override fun contactRepository(accountId: String): ContactRepository? =
        activeSessions[accountId]?.repositories?.contacts

    override fun fileRepository(accountId: String): FileRepository? =
        activeSessions[accountId]?.repositories?.files

    override fun filterRepository(accountId: String): FilterRepository? =
        activeSessions[accountId]?.repositories?.filters

    override fun accountSecurityRepository(accountId: String): AccountSecurityRepository? =
        activeSessions[accountId]?.repositories?.security

    override fun observeUnifiedInbox(): Flow<List<UnifiedEmailSummary>> =
        unifiedInboxAggregator.observe()

    override fun composeRepositories(accountId: String): ComposeRepositories? =
        activeSessions[accountId]?.repositories?.compose

    override suspend fun sync(accountId: String): AppResult<Unit> =
        activeSessions[accountId]?.sync()
            ?: AppResult.Failure(AppError.Authentication("Account session is not connected"))

    override suspend fun syncConnected(): Map<String, AppResult<Unit>> {
        val results = mutableMapOf<String, AppResult<Unit>>()
        activeSessions.toMap().forEach { (accountId, session) ->
            results[accountId] = session.sync()
        }
        return results
    }

    override suspend fun flushPendingMutations(): Map<String, AppResult<Unit>> = activeSessions
        .toMap()
        .mapValues { (_, session) -> session.repositories.mail.flushPendingMutations() }

    override suspend fun registerPushAccounts(
        fcmToken: String,
        relayBaseUrl: String,
    ): List<AppResult<Unit>> = activeSessions
        .toMap()
        .map { (accountId, session) ->
            pushRegistrationManager
                .register(
                    accountId = accountId,
                    accountLabel = session.account.notificationLabel(),
                    fcmToken = fcmToken,
                    relayBaseUrl = relayBaseUrl,
                ).toUnitResult()
        }

    override suspend fun renewPushAccounts(): List<AppResult<Unit>> {
        val registrations =
            when (val stored = pushRegistrationManager.registrations()) {
                is AppResult.Success -> stored.value
                is AppResult.Failure -> return listOf(stored)
            }
        return registrations.mapNotNull { registration ->
            val token = registration.fcmToken ?: return@mapNotNull null
            val session = activeSessions[registration.accountId] ?: return@mapNotNull null
            pushRegistrationManager
                .register(
                    accountId = registration.accountId,
                    accountLabel = session.account.notificationLabel(),
                    fcmToken = token,
                    relayBaseUrl = registration.relayBaseUrl,
                ).toUnitResult()
        }
    }

    override suspend fun accountIdForPush(deviceClientId: String): AppResult<String?> =
        pushRegistrationManager.accountIdForDeviceClientId(deviceClientId)

    override suspend fun fetchNewMailNotification(accountId: String): AppResult<EmailSummary?> =
        activeSessions[accountId]?.push?.notificationMailFetcher?.fetchAndClaim()
            ?: AppResult.Failure(AppError.Authentication("Account session is not connected"))

    override fun closeAll() {
        activeSessions.values.forEach(ActiveAccountSession::close)
        activeSessions.clear()
        mutableSessions.value = emptyMap()
        publishUnifiedSources()
    }

    private suspend fun restore(account: AccountSummary) {
        mutableSessions.publish(account.id, AccountSessionStatus.CONNECTING)
        when (val stored = credentialStore.load(account.id)) {
            is AppResult.Failure -> publishFailure(account.id, stored.error)

            is AppResult.Success -> {
                val credentials = stored.value
                if (credentials == null) {
                    publishFailure(account.id, AppError.Authentication())
                } else {
                    establish(credentials, account)
                }
            }
        }
    }

    private suspend fun establish(
        credentials: AccountCredentials,
        existing: AccountSummary?,
    ): AppResult<AccountSummary> {
        mutableSessions.publish(credentials.accountId, AccountSessionStatus.CONNECTING)
        val resources = clientFactory.createResources(credentials, accountDispatcher)
        return when (
            val connected =
                connectResources(resources) {
                    publishFailure(credentials.accountId, it)
                }
        ) {
            is AppResult.Failure -> connected

            is AppResult.Success ->
                persist(
                    resources = resources,
                    connected = connected.value,
                    existing = existing,
                    connectingAccountId = credentials.accountId,
                )
        }
    }

    private suspend fun persist(
        resources: SessionResources,
        connected: ConnectedAccount,
        existing: AccountSummary?,
        connectingAccountId: String,
    ): AppResult<AccountSummary> {
        val credentials = resources.client.currentCredentials
        if (connectingAccountId != credentials.accountId) {
            mutableSessions.value -= connectingAccountId
            credentialStore.remove(connectingAccountId)
        }
        val account = connected.toAccountSummary(credentials, existing, runtime.clock)
        val saveResult = credentialStore.save(credentials)
        if (saveResult is AppResult.Failure) {
            resources.close()
            publishFailure(account.id, saveResult.error)
            return saveResult
        }
        return register(resources, account, existing)
    }

    private suspend fun register(
        resources: SessionResources,
        account: AccountSummary,
        existing: AccountSummary?,
    ): AppResult<AccountSummary> {
        val store = mailStoreFactory.open(account.id)
        val registryResult = accountRegistry.add(account)
        if (registryResult is AppResult.Failure) {
            resources.close()
            store.close()
            if (existing == null) {
                credentialStore.remove(account.id)
            }
            publishFailure(account.id, registryResult.error)
            return registryResult
        }

        val activeSession = activeSessionFactory.create(resources, account, store)
        activeSession.observeConnectivity(runtime.connectivity)
        activeSession.observeForeground(runtime.foreground)
        activeSessions.put(account.id, activeSession)?.close()
        publishUnifiedSources()
        mutableSessions.publish(
            accountId = account.id,
            status = AccountSessionStatus.CONNECTED,
            features = resources.client.featureAvailability(),
        )
        accountRegistry.updateConnection(account.id, true, null)
        return AppResult.Success(account)
    }

    private suspend fun publishFailure(accountId: String, error: AppError) {
        mutableSessions.publish(accountId, AccountSessionStatus.ERROR, error)
        accountRegistry.updateConnection(accountId, false, SESSION_ERROR_MESSAGE)
    }

    private fun publishUnifiedSources() {
        unifiedSources.value =
            activeSessions.values.map { session ->
                UnifiedInboxSource(
                    account = session.account,
                    repository = session.repositories.mail,
                )
            }
        calendarSources.value =
            activeSessions.mapNotNull { (accountId, session) ->
                session.repositories.calendar?.let { calendar -> accountId to calendar }
            }.toMap()
    }
}
