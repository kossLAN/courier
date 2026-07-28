package dev.kosslan.mail.core.data.sync

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.mail.MailRemoteDataSource
import dev.kosslan.mail.core.data.mail.mailResult
import dev.kosslan.mail.core.data.mail.toStored
import dev.kosslan.mail.core.database.AccountMailStore
import dev.kosslan.mail.core.database.StoredEmail
import dev.kosslan.mail.core.database.StoredEmailPage
import dev.kosslan.mail.core.jmap.EmailDeltaResult
import dev.kosslan.mail.core.jmap.EmailGetResult
import dev.kosslan.mail.core.jmap.EmailQueryOptions
import dev.kosslan.mail.core.jmap.EmailQueryResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal interface EmailSyncStore {
    suspend fun page(mailboxId: String): StoredEmailPage

    suspend fun replacePage(mailboxId: String, page: StoredEmailPage)

    suspend fun emailState(): String?

    suspend fun setEmailState(state: String)
}

internal interface EmailSyncRemote {
    suspend fun deltas(
        mailboxId: String,
        sinceQueryState: String,
        sinceEmailState: String?,
    ): EmailDeltaResult?

    suspend fun query(mailboxId: String, options: EmailQueryOptions): EmailQueryResult

    suspend fun get(ids: List<String>): EmailGetResult
}

internal data class EmailSyncResult(val fullRebuild: Boolean)

internal class EmailDeltaSyncer(
    private val store: EmailSyncStore,
    private val remote: EmailSyncRemote,
) {
    private val mutex = Mutex()

    suspend fun sync(mailboxId: String, limit: Int): AppResult<EmailSyncResult> = mutex.withLock {
        mailResult {
            val page = store.page(mailboxId)
            // The caller's limit is only a floor: loading further pages
            // deepens the cached window, and sync must preserve that depth
            // instead of truncating it back to the default window.
            val windowLimit = maxOf(limit, page.emails.size)
            if (!page.isCompleteWindow(windowLimit)) {
                return@mailResult fullRebuild(mailboxId, windowLimit)
            }
            val delta =
                remote.deltas(
                    mailboxId = mailboxId,
                    sinceQueryState = page.queryState,
                    sinceEmailState = store.emailState(),
                )
            if (delta == null) {
                return@mailResult fullRebuild(mailboxId, windowLimit)
            }
            val nextPage = page.apply(delta, windowLimit)
                ?: return@mailResult fullRebuild(mailboxId, windowLimit)
            store.replacePage(mailboxId, nextPage)
            store.setEmailState(delta.newEmailState)
            EmailSyncResult(fullRebuild = false)
        }
    }

    private suspend fun fullRebuild(mailboxId: String, limit: Int): EmailSyncResult {
        val query = remote.query(mailboxId, EmailQueryOptions(limit = limit))
        val fetched = remote.get(query.ids)
        val byId = fetched.list.associateBy { it.id }
        val emails = query.ids.mapNotNull(byId::get).map { it.toStored() }
        require(emails.size == query.ids.size) {
            "Email/get omitted ids returned by Email/query"
        }
        store.replacePage(
            mailboxId,
            StoredEmailPage(
                emails = emails,
                queryState = query.queryState,
                total = query.total,
            ),
        )
        store.setEmailState(fetched.state)
        return EmailSyncResult(fullRebuild = true)
    }
}

internal class DatabaseEmailSyncStore(private val store: AccountMailStore) : EmailSyncStore {
    override suspend fun page(mailboxId: String): StoredEmailPage =
        store.observeEmailPage(mailboxId).first()

    override suspend fun replacePage(mailboxId: String, page: StoredEmailPage) {
        store.replaceEmailPage(
            mailboxId = mailboxId,
            position = 0,
            emails = page.emails,
            queryState = page.queryState,
            total = page.total,
        )
    }

    override suspend fun emailState(): String? = store.syncState(EMAIL_COLLECTION)

    override suspend fun setEmailState(state: String) {
        store.setSyncState(EMAIL_COLLECTION, state)
    }
}

internal class RemoteEmailSyncSource(private val remote: MailRemoteDataSource) : EmailSyncRemote {
    override suspend fun deltas(
        mailboxId: String,
        sinceQueryState: String,
        sinceEmailState: String?,
    ): EmailDeltaResult? = remote.syncEmailDeltas(mailboxId, sinceQueryState, sinceEmailState)

    override suspend fun query(mailboxId: String, options: EmailQueryOptions): EmailQueryResult =
        remote.queryEmails(mailboxId, options)

    override suspend fun get(ids: List<String>): EmailGetResult = remote.getEmails(ids)
}

private fun StoredEmailPage.isCompleteWindow(limit: Int): Boolean =
    queryState.isNotBlank() && emails.size >= minOf(limit, total)

private fun StoredEmailPage.apply(delta: EmailDeltaResult, limit: Int): StoredEmailPage? {
    val changed = delta.changedEmails.associateBy { it.id }
    if (delta.added.any { it.id !in changed }) return null
    val removed = (delta.removed + delta.destroyed).toSet()
    val output =
        emails
            .filterNot { it.id in removed }
            .map { current -> changed[current.id]?.toStored() ?: current }
            .toMutableList()
    delta.added.sortedBy { it.index }.forEach { added ->
        output.add(minOf(added.index, output.size), changed.getValue(added.id).toStored())
    }
    return StoredEmailPage(
        emails = output.distinctBy(StoredEmail::id).take(limit),
        queryState = delta.newQueryState,
        total = delta.total,
    )
}

private const val EMAIL_COLLECTION = "Email"
