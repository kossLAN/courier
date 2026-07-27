package dev.kosslan.mail.core.data.di

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.kosslan.mail.core.common.Clock
import dev.kosslan.mail.core.data.auth.AndroidCredentialStore
import dev.kosslan.mail.core.data.auth.AndroidKeyChainCertificateSource
import dev.kosslan.mail.core.data.auth.CredentialStore
import dev.kosslan.mail.core.data.auth.DefaultPairingService
import dev.kosslan.mail.core.data.auth.HandoffStateGenerator
import dev.kosslan.mail.core.data.auth.PairingService
import dev.kosslan.mail.core.data.auth.SecureHandoffStateGenerator
import dev.kosslan.mail.core.data.auth.WebmailHandoffProtocol
import dev.kosslan.mail.core.data.avatar.DuckDuckGoSenderFaviconRepository
import dev.kosslan.mail.core.data.avatar.SenderFaviconRepository
import dev.kosslan.mail.core.data.cache.BlobCache
import dev.kosslan.mail.core.data.cache.DiskBlobCache
import dev.kosslan.mail.core.data.compose.AndroidAttachmentContentReader
import dev.kosslan.mail.core.data.compose.AttachmentContentReader
import dev.kosslan.mail.core.data.mail.AndroidAttachmentDocumentWriter
import dev.kosslan.mail.core.data.mail.AttachmentDocumentWriter
import dev.kosslan.mail.core.data.outbox.AndroidConnectivity
import dev.kosslan.mail.core.data.outbox.Connectivity
import dev.kosslan.mail.core.data.push.DefaultPushRelay
import dev.kosslan.mail.core.data.push.PersistentPushRegistrationStorage
import dev.kosslan.mail.core.data.push.PushRegistrationStorage
import dev.kosslan.mail.core.data.push.PushRelay
import dev.kosslan.mail.core.data.settings.DefaultSettingsRepository
import dev.kosslan.mail.core.data.settings.SettingsRepository
import dev.kosslan.mail.core.database.AccountMailStoreFactory
import dev.kosslan.mail.core.database.RoomAccountMailStoreFactory
import dev.kosslan.mail.core.datastore.AccountRegistryStorage
import dev.kosslan.mail.core.datastore.AndroidAccountRegistryStorage
import dev.kosslan.mail.core.datastore.AndroidAppSettingsStorage
import dev.kosslan.mail.core.datastore.AndroidPushRegistrationStore
import dev.kosslan.mail.core.datastore.AppSettingsStorage
import dev.kosslan.mail.core.datastore.PushRegistrationStore
import dev.kosslan.mail.core.jmap.ClientCertificateSource
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient

@Qualifier
@Retention(AnnotationRetention.BINARY)
internal annotation class IoDispatcher

@Qualifier
@Retention(AnnotationRetention.BINARY)
internal annotation class DefaultDispatcher

@Qualifier
@Retention(AnnotationRetention.BINARY)
internal annotation class ApplicationScope

@Module
@InstallIn(SingletonComponent::class)
internal object DataRuntimeModule {
    @Provides
    @Singleton
    fun provideClock(): Clock = Clock.System

    @Provides
    @IoDispatcher
    fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

    @Provides
    @DefaultDispatcher
    fun provideDefaultDispatcher(): CoroutineDispatcher = Dispatchers.Default

    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(
        @DefaultDispatcher dispatcher: CoroutineDispatcher,
    ): CoroutineScope = CoroutineScope(
        SupervisorJob() + dispatcher + CoroutineName(APPLICATION_SCOPE_NAME),
    )

    @Provides
    @Singleton
    fun provideHttpClient(): OkHttpClient = OkHttpClient()
}

@Module
@InstallIn(SingletonComponent::class)
internal object AccountDataModule {
    @Provides
    @Singleton
    fun provideCredentialStore(
        @ApplicationContext context: Context,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
    ): CredentialStore = AndroidCredentialStore(context, ioDispatcher)

    @Provides
    @Singleton
    fun provideAccountRegistryStorage(
        @ApplicationContext context: Context,
        @ApplicationScope applicationScope: CoroutineScope,
    ): AccountRegistryStorage = AndroidAccountRegistryStorage(context, applicationScope)

    @Provides
    @Singleton
    fun provideAccountMailStoreFactory(
        @ApplicationContext context: Context,
    ): AccountMailStoreFactory = RoomAccountMailStoreFactory(context)

    @Provides
    @Singleton
    fun provideClientCertificateSource(
        @ApplicationContext context: Context,
    ): ClientCertificateSource = AndroidKeyChainCertificateSource(context)

    @Provides
    @Singleton
    fun providePairingService(
        httpClient: OkHttpClient,
        certificateSource: ClientCertificateSource,
        clock: Clock,
    ): PairingService = DefaultPairingService(httpClient, certificateSource, clock)

    @Provides
    @Singleton
    fun provideWebmailHandoffProtocol(clock: Clock): WebmailHandoffProtocol =
        WebmailHandoffProtocol(clock)

    @Provides
    @Singleton
    fun provideHandoffStateGenerator(): HandoffStateGenerator = SecureHandoffStateGenerator()

    @Provides
    @Singleton
    fun provideAttachmentDocumentWriter(
        @ApplicationContext context: Context,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
    ): AttachmentDocumentWriter = AndroidAttachmentDocumentWriter(context, ioDispatcher)

    @Provides
    @Singleton
    fun provideAttachmentContentReader(
        @ApplicationContext context: Context,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
    ): AttachmentContentReader = AndroidAttachmentContentReader(context, ioDispatcher)

    @Provides
    @Singleton
    fun provideConnectivity(@ApplicationContext context: Context): Connectivity =
        AndroidConnectivity(context)
}

@Module
@InstallIn(SingletonComponent::class)
internal object CacheDataModule {
    @Provides
    @Singleton
    fun provideBlobCache(
        @ApplicationContext context: Context,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
        clock: Clock,
    ): BlobCache = DiskBlobCache(
        root = context.cacheDir.resolve(BLOB_CACHE_DIRECTORY),
        ioDispatcher = ioDispatcher,
        clock = clock,
    )

    @Provides
    @Singleton
    fun provideSenderFaviconRepository(
        httpClient: OkHttpClient,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
    ): SenderFaviconRepository = DuckDuckGoSenderFaviconRepository(
        httpClient = httpClient,
        ioDispatcher = ioDispatcher,
    )
}

@Module
@InstallIn(SingletonComponent::class)
internal object SettingsDataModule {
    @Provides
    @Singleton
    fun provideAppSettingsStorage(
        @ApplicationContext context: Context,
        @ApplicationScope applicationScope: CoroutineScope,
    ): AppSettingsStorage = AndroidAppSettingsStorage(context, applicationScope)

    @Provides
    @Singleton
    fun provideSettingsRepository(storage: AppSettingsStorage): SettingsRepository =
        DefaultSettingsRepository(storage)
}

@Module
@InstallIn(SingletonComponent::class)
internal object PushDataModule {
    @Provides
    @Singleton
    fun providePushRegistrationStore(
        @ApplicationContext context: Context,
        @ApplicationScope applicationScope: CoroutineScope,
    ): PushRegistrationStore = AndroidPushRegistrationStore(context, applicationScope)

    @Provides
    @Singleton
    fun providePushRegistrationStorage(store: PushRegistrationStore): PushRegistrationStorage =
        PersistentPushRegistrationStorage(store)

    @Provides
    @Singleton
    fun providePushRelay(httpClient: OkHttpClient, clock: Clock): PushRelay =
        DefaultPushRelay(httpClient, clock)
}

private const val APPLICATION_SCOPE_NAME: String = "application"
private const val BLOB_CACHE_DIRECTORY: String = "blobs"
