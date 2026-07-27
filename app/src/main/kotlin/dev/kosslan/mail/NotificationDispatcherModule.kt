package dev.kosslan.mail

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

@Qualifier
@Retention(AnnotationRetention.BINARY)
internal annotation class NotificationIoDispatcher

@Module
@InstallIn(SingletonComponent::class)
internal object NotificationDispatcherModule {
    @Provides
    @NotificationIoDispatcher
    fun provideNotificationIoDispatcher(): CoroutineDispatcher = Dispatchers.IO
}
