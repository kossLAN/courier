package dev.kosslan.mail.core.data.session

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.calendar.CalendarRepository
import dev.kosslan.mail.core.data.compose.ComposeRepositories
import dev.kosslan.mail.core.data.contact.ContactRepository
import dev.kosslan.mail.core.data.files.FileRepository
import dev.kosslan.mail.core.data.filter.FilterRepository
import dev.kosslan.mail.core.data.mail.MailRepository
import dev.kosslan.mail.core.data.outbox.Connectivity
import dev.kosslan.mail.core.data.outbox.observeConnectivityRegain
import dev.kosslan.mail.core.data.push.NotificationMailFetcher
import dev.kosslan.mail.core.data.push.PushJmapDataSource
import dev.kosslan.mail.core.data.security.AccountSecurityRepository
import dev.kosslan.mail.core.data.sync.SyncEngine
import dev.kosslan.mail.core.database.AccountMailStore
import dev.kosslan.mail.core.model.AccountSummary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow

internal class ActiveAccountSession(
    val account: AccountSummary,
    private val client: SessionClient,
    private val scope: CoroutineScope,
    private val store: AccountMailStore,
    val repositories: ActiveRepositories,
    val syncEngine: SyncEngine,
    val push: ActivePushSession,
) {
    fun observeConnectivity(connectivity: Connectivity) {
        observeConnectivityRegain(scope, connectivity) {
            sync()
        }
    }

    fun observeForeground(foreground: Flow<Boolean>) {
        ForegroundSyncMonitor(
            scope = scope,
            foreground = foreground,
            stateChanges = client::stateChanges,
            stateTokens = client::mailStateTokens,
            sync = ::sync,
        ).start()
    }

    suspend fun sync(): AppResult<Unit> = syncSessionData(
        syncMail = syncEngine::sync,
        refreshContacts = repositories.contacts?.let { contacts -> { contacts.refresh() } },
        refreshCalendar = repositories.calendar?.let { calendar -> { calendar.refresh() } },
    )

    fun close() {
        client.close()
        scope.cancel()
        store.close()
    }
}

/**
 * One account sync pass: mail first, then the productivity caches. The first
 * failure stops the chain so its typed error reaches the caller unchanged.
 */
internal suspend fun syncSessionData(
    syncMail: suspend () -> AppResult<Unit>,
    refreshContacts: (suspend () -> AppResult<Unit>)?,
    refreshCalendar: (suspend () -> AppResult<Unit>)?,
): AppResult<Unit> {
    var result: AppResult<Unit> = syncMail()
    listOfNotNull(refreshContacts, refreshCalendar).forEach { refresh ->
        if (result is AppResult.Success) {
            result = refresh()
        }
    }
    return result
}

internal data class ActiveRepositories(
    val mail: MailRepository,
    val compose: ComposeRepositories,
    val calendar: CalendarRepository?,
    val contacts: ContactRepository?,
    val files: FileRepository?,
    val filters: FilterRepository?,
    val security: AccountSecurityRepository?,
)

internal data class ActivePushSession(
    val remote: PushJmapDataSource,
    val notificationMailFetcher: NotificationMailFetcher,
)
