package dev.kosslan.mail.core.data.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.kosslan.mail.core.common.Clock
import dev.kosslan.mail.core.data.auth.CredentialStore
import dev.kosslan.mail.core.data.cache.BlobCache
import dev.kosslan.mail.core.data.compose.AttachmentContentReader
import dev.kosslan.mail.core.data.outbox.Connectivity
import dev.kosslan.mail.core.data.push.PushRegistrationStorage
import dev.kosslan.mail.core.data.push.PushRelay
import dev.kosslan.mail.core.data.session.AccountBootstrapper
import dev.kosslan.mail.core.data.session.AccountSessionManager
import dev.kosslan.mail.core.data.session.DefaultAccountSessionManager
import dev.kosslan.mail.core.data.session.ForegroundState
import dev.kosslan.mail.core.data.session.JmapSessionClientFactory
import dev.kosslan.mail.core.data.session.ProcessForegroundState
import dev.kosslan.mail.core.data.session.SessionClientFactory
import dev.kosslan.mail.core.data.session.SessionRuntimeDependencies
import dev.kosslan.mail.core.data.work.SyncWorkScheduler
import dev.kosslan.mail.core.database.AccountMailStoreFactory
import dev.kosslan.mail.core.datastore.AccountRegistryStorage
import dev.kosslan.mail.core.jmap.ClientCertificateSource
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import okhttp3.OkHttpClient

@Module
@InstallIn(SingletonComponent::class)
internal object SessionModule {
    @Provides
    @Singleton
    fun provideSessionClientFactory(
        httpClient: OkHttpClient,
        certificateSource: ClientCertificateSource,
        credentialStore: CredentialStore,
        clock: Clock,
    ): SessionClientFactory = JmapSessionClientFactory(
        baseHttpClient = httpClient,
        certificateSource = certificateSource,
        credentialStore = credentialStore,
        clock = clock,
    )

    @Provides
    @Singleton
    fun provideSessionRuntimeDependencies(
        clock: Clock,
        connectivity: Connectivity,
        syncWorkScheduler: SyncWorkScheduler,
        attachmentContentReader: AttachmentContentReader,
        pushRegistrationStorage: PushRegistrationStorage,
        pushRelay: PushRelay,
    ): SessionRuntimeDependencies = SessionRuntimeDependencies(
        clock = clock,
        connectivity = connectivity,
        outboxWorkScheduler = syncWorkScheduler,
        attachmentContentReader = attachmentContentReader,
        sendWorkScheduler = syncWorkScheduler,
        pushRegistrationStorage = pushRegistrationStorage,
        pushRelay = pushRelay,
    )

    @Provides
    @Singleton
    fun provideSessionProcessDependencies(blobCache: BlobCache): SessionProcessDependencies =
        SessionProcessDependencies(ProcessForegroundState(), blobCache)

    @Provides
    @Singleton
    fun provideAccountSessionManager(
        credentialStore: CredentialStore,
        accountRegistry: AccountRegistryStorage,
        clientFactory: SessionClientFactory,
        mailStoreFactory: AccountMailStoreFactory,
        @DefaultDispatcher accountDispatcher: CoroutineDispatcher,
        runtime: SessionRuntimeDependencies,
        processDependencies: SessionProcessDependencies,
    ): AccountSessionManager = DefaultAccountSessionManager(
        credentialStore = credentialStore,
        accountRegistry = accountRegistry,
        clientFactory = clientFactory,
        mailStoreFactory = mailStoreFactory,
        accountDispatcher = accountDispatcher,
        runtime =
            runtime.copy(
                foreground = processDependencies.foregroundState.observe(),
                blobCache = processDependencies.blobCache,
            ),
    )

    @Provides
    @Singleton
    fun provideAccountBootstrapper(
        accountSessionManager: AccountSessionManager,
        @ApplicationScope applicationScope: CoroutineScope,
    ): AccountBootstrapper = AccountBootstrapper(accountSessionManager, applicationScope)
}

internal data class SessionProcessDependencies(
    val foregroundState: ForegroundState,
    val blobCache: BlobCache,
)
