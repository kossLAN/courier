package dev.kosslan.mail.core.data.session

import dev.kosslan.mail.core.data.compose.ComposeRepositories
import dev.kosslan.mail.core.data.compose.DatabaseDraftStorage
import dev.kosslan.mail.core.data.compose.DatabaseIdentityStorage
import dev.kosslan.mail.core.data.compose.DatabaseTemplateStorage
import dev.kosslan.mail.core.data.compose.DefaultComposeRepository
import dev.kosslan.mail.core.data.compose.DefaultIdentityRepository
import dev.kosslan.mail.core.data.compose.DefaultTemplateRepository
import dev.kosslan.mail.core.data.contact.DatabaseContactStorage
import dev.kosslan.mail.core.data.contact.DefaultContactRepository
import dev.kosslan.mail.core.data.files.DatabaseFileStorage
import dev.kosslan.mail.core.data.files.DefaultFileRepository
import dev.kosslan.mail.core.data.filter.DefaultFilterRepository
import dev.kosslan.mail.core.data.mail.DefaultMailRepository
import dev.kosslan.mail.core.data.mail.MailRepository
import dev.kosslan.mail.core.data.outbox.DatabaseOutboxStorage
import dev.kosslan.mail.core.data.outbox.EmailOutbox
import dev.kosslan.mail.core.data.outbox.RemoteMutationExecutor
import dev.kosslan.mail.core.data.push.DatabaseNotificationDedupe
import dev.kosslan.mail.core.data.push.JmapNotificationMailSource
import dev.kosslan.mail.core.data.push.NotificationMailFetcher
import dev.kosslan.mail.core.data.security.DefaultAccountSecurityRepository
import dev.kosslan.mail.core.data.sync.SyncEngine
import dev.kosslan.mail.core.database.AccountMailStore
import dev.kosslan.mail.core.model.AccountSummary
import java.util.UUID

/**
 * Builds the repositories and lifecycle collaborators owned by one connected account session.
 */
internal class ActiveAccountSessionFactory(private val runtime: SessionRuntimeDependencies) {
    fun create(
        resources: SessionResources,
        account: AccountSummary,
        store: AccountMailStore,
    ): ActiveAccountSession {
        val outbox = createOutbox(resources, store)
        return ActiveAccountSession(
            account = account,
            client = resources.client,
            scope = resources.scope,
            store = store,
            repositories = createRepositories(resources, account, store, outbox),
            syncEngine =
                SyncEngine(
                    store = store,
                    remote = resources.client.mailRemoteDataSource,
                    outbox = outbox,
                ),
            push = createPushSession(resources, store, account.id),
        )
    }

    private fun createOutbox(resources: SessionResources, store: AccountMailStore): EmailOutbox =
        EmailOutbox(
            storage = DatabaseOutboxStorage(store),
            remote = RemoteMutationExecutor(resources.client.mailRemoteDataSource),
            connectivity = runtime.connectivity,
            clock = runtime.clock,
            idFactory = { UUID.randomUUID().toString() },
            onQueued = runtime.outboxWorkScheduler::schedule,
        )

    private fun createRepositories(
        resources: SessionResources,
        account: AccountSummary,
        store: AccountMailStore,
        outbox: EmailOutbox,
    ): ActiveRepositories {
        val mail =
            DefaultMailRepository(
                store = store,
                remote = resources.client.mailRemoteDataSource,
                clock = runtime.clock,
                outbox = outbox,
                connectivity = runtime.connectivity,
                accountId = account.id,
                blobCache = runtime.blobCache,
            )
        return ActiveRepositories(
            mail = mail,
            compose = resources.client.createComposeRepositories(account.id, store, mail),
            calendar =
                createCalendarRepository(
                    localAccountId = account.id,
                    organizerEmail = account.email,
                    store = store,
                    resources = resources,
                ),
            contacts =
                if (resources.client.supportsContacts) {
                    DefaultContactRepository(
                        storage = DatabaseContactStorage(store),
                        remote = resources.client.contactRemoteDataSource,
                    )
                } else {
                    null
                },
            files =
                if (resources.client.supportsFiles) {
                    DefaultFileRepository(
                        storage = DatabaseFileStorage(store),
                        remote = resources.client.fileRemoteDataSource,
                        contentReader = runtime.attachmentContentReader,
                    )
                } else {
                    null
                },
            filters =
                if (resources.client.supportsFilters || resources.client.supportsVacation) {
                    DefaultFilterRepository(resources.client.filterRemoteDataSource)
                } else {
                    null
                },
            security =
                if (resources.client.supportsAccountSecurity) {
                    DefaultAccountSecurityRepository(
                        remote = resources.client.accountSecurityRemoteDataSource,
                        persistPassword = resources.client::replacePassword,
                    )
                } else {
                    null
                },
        )
    }

    private fun SessionClient.createComposeRepositories(
        accountId: String,
        store: AccountMailStore,
        originMail: MailRepository,
    ): ComposeRepositories = ComposeRepositories(
        drafts =
            DefaultComposeRepository(
                accountId = accountId,
                storage = DatabaseDraftStorage(store),
                remote = submissionRemoteDataSource,
                attachmentReader = runtime.attachmentContentReader,
                sendWorkScheduler = runtime.sendWorkScheduler,
                clock = runtime.clock,
                originMail = originMail,
            ),
        identities =
            DefaultIdentityRepository(
                storage = DatabaseIdentityStorage(store),
                remote = identityRemoteDataSource,
            ),
        templates =
            DefaultTemplateRepository(
                storage = DatabaseTemplateStorage(store),
                clock = runtime.clock,
                idFactory = { UUID.randomUUID().toString() },
            ),
    )

    private fun createPushSession(
        resources: SessionResources,
        store: AccountMailStore,
        accountId: String,
    ): ActivePushSession = ActivePushSession(
        remote = resources.client.pushRemoteDataSource,
        notificationMailFetcher =
            NotificationMailFetcher(
                source = JmapNotificationMailSource(resources.client.mailRemoteDataSource),
                dedupe = DatabaseNotificationDedupe(store),
                clock = runtime.clock,
                accountId = accountId,
            ),
    )
}
