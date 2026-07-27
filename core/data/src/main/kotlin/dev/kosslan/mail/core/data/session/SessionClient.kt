package dev.kosslan.mail.core.data.session

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.common.Clock
import dev.kosslan.mail.core.data.auth.AccountCredentials
import dev.kosslan.mail.core.data.cache.BlobCache
import dev.kosslan.mail.core.data.cache.UnavailableBlobCache
import dev.kosslan.mail.core.data.calendar.CalendarRemoteDataSource
import dev.kosslan.mail.core.data.compose.AttachmentContentReader
import dev.kosslan.mail.core.data.compose.IdentityRemoteDataSource
import dev.kosslan.mail.core.data.compose.SendWorkScheduler
import dev.kosslan.mail.core.data.compose.SubmissionRemoteDataSource
import dev.kosslan.mail.core.data.compose.UnavailableIdentityRemoteDataSource
import dev.kosslan.mail.core.data.compose.UnavailableSubmissionRemoteDataSource
import dev.kosslan.mail.core.data.contact.ContactRemoteDataSource
import dev.kosslan.mail.core.data.files.FileRemoteDataSource
import dev.kosslan.mail.core.data.filter.FilterRemoteDataSource
import dev.kosslan.mail.core.data.mail.MailRemoteDataSource
import dev.kosslan.mail.core.data.outbox.Connectivity
import dev.kosslan.mail.core.data.push.PushJmapDataSource
import dev.kosslan.mail.core.data.push.PushRegistrationStorage
import dev.kosslan.mail.core.data.push.PushRelay
import dev.kosslan.mail.core.data.push.UnavailablePushRegistrationStorage
import dev.kosslan.mail.core.data.push.UnavailablePushRelay
import dev.kosslan.mail.core.data.security.AccountSecurityRemoteDataSource
import dev.kosslan.mail.core.data.work.OutboxWorkScheduler
import dev.kosslan.mail.core.jmap.MailStateTokens
import dev.kosslan.mail.core.jmap.StateChange
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf

internal data class SessionRuntimeDependencies(
    val clock: Clock = Clock.System,
    val connectivity: Connectivity = Connectivity { true },
    val outboxWorkScheduler: OutboxWorkScheduler = OutboxWorkScheduler {},
    val attachmentContentReader: AttachmentContentReader =
        AttachmentContentReader {
            AppResult.Failure(AppError.Storage("Attachment reader missing"))
        },
    val sendWorkScheduler: SendWorkScheduler = SendWorkScheduler { _, _, _, _ -> },
    val pushRegistrationStorage: PushRegistrationStorage = UnavailablePushRegistrationStorage,
    val pushRelay: PushRelay = UnavailablePushRelay,
    val foreground: Flow<Boolean> = flowOf(false),
    val blobCache: BlobCache = UnavailableBlobCache,
)

internal fun interface SessionClientFactory {
    fun create(credentials: AccountCredentials): SessionClient
}

internal interface SessionClient {
    val currentCredentials: AccountCredentials

    val mailRemoteDataSource: MailRemoteDataSource

    fun stateChanges(): Flow<StateChange> = emptyFlow()

    suspend fun mailStateTokens(): AppResult<MailStateTokens> =
        AppResult.Failure(AppError.Network("State-token polling is unavailable"))

    val pushRemoteDataSource: PushJmapDataSource
        get() = dev.kosslan.mail.core.data.push.UnavailablePushJmapDataSource

    val submissionRemoteDataSource: SubmissionRemoteDataSource
        get() = UnavailableSubmissionRemoteDataSource

    val identityRemoteDataSource: IdentityRemoteDataSource
        get() = UnavailableIdentityRemoteDataSource

    val supportsCalendars: Boolean
        get() = false

    val calendarRemoteDataSource: CalendarRemoteDataSource
        get() = error("Calendar remote data source is unavailable")

    val supportsContacts: Boolean
        get() = false

    val contactRemoteDataSource: ContactRemoteDataSource
        get() = error("Contacts remote data source is unavailable")

    val supportsFiles: Boolean
        get() = false

    val fileRemoteDataSource: FileRemoteDataSource
        get() = error("Files remote data source is unavailable")

    val supportsFilters: Boolean
        get() = false

    val supportsVacation: Boolean
        get() = false

    val filterRemoteDataSource: FilterRemoteDataSource
        get() = error("Filters remote data source is unavailable")

    val supportsAccountSecurity: Boolean
        get() = false

    val accountSecurityRemoteDataSource: AccountSecurityRemoteDataSource
        get() = error("Account security remote data source is unavailable")

    suspend fun replacePassword(newPassword: String): AppResult<Unit> =
        AppResult.Failure(AppError.Authentication("Password authentication is unavailable"))

    suspend fun connect(): ConnectedAccount

    fun close()
}

internal data class ConnectedAccount(val displayName: String, val email: String)

internal class CredentialPersistenceException : IllegalStateException()
