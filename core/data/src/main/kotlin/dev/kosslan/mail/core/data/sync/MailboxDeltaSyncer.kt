package dev.kosslan.mail.core.data.sync

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.mail.MailRemoteDataSource
import dev.kosslan.mail.core.data.mail.mailResult
import dev.kosslan.mail.core.data.mail.toStored
import dev.kosslan.mail.core.database.AccountMailStore
import dev.kosslan.mail.core.database.StoredMailbox
import dev.kosslan.mail.core.jmap.MailboxDeltaResult
import dev.kosslan.mail.core.jmap.MailboxGetResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal interface MailboxSyncStore {
    suspend fun mailboxes(): List<StoredMailbox>

    suspend fun state(): String?

    suspend fun replace(mailboxes: List<StoredMailbox>, state: String)
}

internal interface MailboxSyncRemote {
    suspend fun deltas(sinceState: String): MailboxDeltaResult?

    suspend fun getAll(): MailboxGetResult
}

internal data class MailboxSyncResult(val fullRebuild: Boolean)

internal class MailboxDeltaSyncer(
    private val store: MailboxSyncStore,
    private val remote: MailboxSyncRemote,
) {
    private val mutex = Mutex()

    suspend fun sync(): AppResult<MailboxSyncResult> = mutex.withLock {
        mailResult {
            val state = store.state()
            if (state == null) {
                return@mailResult fullRebuild()
            }
            val delta = remote.deltas(state) ?: return@mailResult fullRebuild()
            val changed = delta.changed.associateBy { mailbox -> mailbox.id }
            val destroyed = delta.destroyed.toSet()
            val existing =
                store
                    .mailboxes()
                    .filterNot { mailbox -> mailbox.id in destroyed }
                    .map { mailbox -> changed[mailbox.id]?.toStored() ?: mailbox }
            val created =
                delta.changed
                    .filterNot { mailbox ->
                        mailbox.id in destroyed ||
                            existing.any { cached -> cached.id == mailbox.id }
                    }.map { mailbox -> mailbox.toStored() }
            store.replace(existing + created, delta.newState)
            MailboxSyncResult(fullRebuild = false)
        }
    }

    private suspend fun fullRebuild(): MailboxSyncResult {
        val response = remote.getAll()
        store.replace(response.list.map { mailbox -> mailbox.toStored() }, response.state)
        return MailboxSyncResult(fullRebuild = true)
    }
}

internal class DatabaseMailboxSyncStore(private val store: AccountMailStore) : MailboxSyncStore {
    override suspend fun mailboxes(): List<StoredMailbox> = store.observeMailboxes().first()

    override suspend fun state(): String? = store.syncState(MAILBOX_COLLECTION)

    override suspend fun replace(mailboxes: List<StoredMailbox>, state: String) {
        store.replaceMailboxes(mailboxes)
        store.setSyncState(MAILBOX_COLLECTION, state)
    }
}

internal class RemoteMailboxSyncSource(private val remote: MailRemoteDataSource) :
    MailboxSyncRemote {
    override suspend fun deltas(sinceState: String): MailboxDeltaResult? =
        remote.syncMailboxDeltas(sinceState)

    override suspend fun getAll(): MailboxGetResult = remote.getMailboxes()
}

private const val MAILBOX_COLLECTION = "Mailbox"
