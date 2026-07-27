package dev.kosslan.mail.core.data.sync

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.mail.MailRemoteDataSource
import dev.kosslan.mail.core.data.outbox.EmailOutbox
import dev.kosslan.mail.core.database.AccountMailStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class SyncEngine(
    private val store: AccountMailStore,
    remote: MailRemoteDataSource,
    private val outbox: EmailOutbox,
) {
    private val syncMutex = Mutex()
    private val emailSyncer =
        EmailDeltaSyncer(
            store = DatabaseEmailSyncStore(store),
            remote = RemoteEmailSyncSource(remote),
        )
    private val mailboxSyncer =
        MailboxDeltaSyncer(
            store = DatabaseMailboxSyncStore(store),
            remote = RemoteMailboxSyncSource(remote),
        )

    suspend fun sync(): AppResult<Unit> = syncMutex.withLock {
        outbox.flush()
        val mailboxes = mailboxSyncer.sync()
        if (mailboxes is AppResult.Failure) {
            return@withLock mailboxes
        }
        val readableMailboxes =
            store
                .observeMailboxes()
                .first()
                .filter { it.mayReadItems }
        readableMailboxes.forEach { mailbox ->
            when (val result = emailSyncer.sync(mailbox.id, DEFAULT_SYNC_WINDOW)) {
                is AppResult.Success -> Unit
                is AppResult.Failure -> return@withLock result
            }
        }
        outbox.flush()
        AppResult.Success(Unit)
    }
}

private const val DEFAULT_SYNC_WINDOW = 25
