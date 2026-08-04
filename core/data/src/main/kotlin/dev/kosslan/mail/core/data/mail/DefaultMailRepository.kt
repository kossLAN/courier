package dev.kosslan.mail.core.data.mail

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.common.Clock
import dev.kosslan.mail.core.data.cache.BlobCache
import dev.kosslan.mail.core.data.cache.UnavailableBlobCache
import dev.kosslan.mail.core.data.outbox.Connectivity
import dev.kosslan.mail.core.data.outbox.EmailMutation
import dev.kosslan.mail.core.data.outbox.EmailOutbox
import dev.kosslan.mail.core.data.outbox.MutationDelivery
import dev.kosslan.mail.core.database.AccountMailStore
import dev.kosslan.mail.core.database.StoredEmail
import dev.kosslan.mail.core.database.StoredEmailMutationSnapshot
import dev.kosslan.mail.core.database.StoredThread
import dev.kosslan.mail.core.jmap.EmailQueryOptions
import dev.kosslan.mail.core.model.EmailAttachment
import dev.kosslan.mail.core.model.EmailBody
import dev.kosslan.mail.core.model.EmailKey
import dev.kosslan.mail.core.model.EmailPage
import dev.kosslan.mail.core.model.EmailThread
import dev.kosslan.mail.core.model.FilenameAttachment
import dev.kosslan.mail.core.model.Mailbox
import dev.kosslan.mail.core.model.ThreadKey
import dev.kosslan.mail.core.model.attachmentDownloadFilename
import dev.kosslan.mail.core.model.findJunkMailbox
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Suppress("TooManyFunctions") // Cohesive cache-first mail adapter.
internal class DefaultMailRepository(
    private val store: AccountMailStore,
    private val remote: MailRemoteDataSource,
    private val clock: Clock,
    private val outbox: EmailOutbox? = null,
    private val connectivity: Connectivity = Connectivity { true },
    // Every EmailSummary this repository emits is keyed by this id, so a blank
    // one would make the merged inbox unable to route a mutation back here.
    private val accountId: String,
    private val blobCache: BlobCache = UnavailableBlobCache,
) : MailRepository {
    private val mutationMutex = Mutex()
    private var pendingMoveUndo: MoveUndo? = null

    override fun observeMailboxes(): Flow<List<Mailbox>> =
        store.observeMailboxes().map { mailboxes -> mailboxes.map { it.toDomain() } }

    override suspend fun refreshMailboxes(): AppResult<Unit> = mailResult {
        val response = remote.getMailboxes()
        store.replaceMailboxes(response.list.map { it.toStored() })
        store.setSyncState(MAILBOX_COLLECTION, response.state)
    }

    override fun observeEmails(mailboxId: String): Flow<EmailPage> =
        store.observeEmailPage(mailboxId).map { it.toDomain(accountId) }

    override fun observePendingMutationCount(): Flow<Int> = store.observeOutboxCount()

    override fun observeIsOnline(): Flow<Boolean> = connectivity.observeOnline()

    override suspend fun refreshEmails(
        mailboxId: String,
        position: Int,
        limit: Int,
    ): AppResult<Unit> = mailResult {
        val query =
            remote.queryEmails(
                mailboxId = mailboxId,
                options = EmailQueryOptions(position = position, limit = limit),
            )
        val fetched = remote.getEmails(query.ids)
        val emailsById = fetched.list.associateBy { it.id }
        val stored = query.ids.mapNotNull(emailsById::get).map { it.toStored() }
        require(stored.size == query.ids.size) {
            "Email/get omitted ids returned by Email/query"
        }
        store.replaceEmailPage(
            mailboxId = mailboxId,
            position = position,
            emails = stored,
            queryState = query.queryState,
            total = query.total,
        )
        store.setSyncState(EMAIL_COLLECTION, fetched.state)
    }

    override suspend fun emailBody(email: EmailKey): AppResult<EmailBody> = mailResult {
        val emailId = email.id
        val cached = store.emailBody(emailId)
        if (cached != null) {
            val accessed = cached.copy(lastAccessedAtEpochMillis = clock.nowEpochMillis())
            store.upsertEmailBody(accessed)
            accessed.toDomain(accountId)
        } else {
            val body = remote.getFullEmail(emailId).toStoredBody(clock.nowEpochMillis())
            store.upsertEmailBody(body)
            body.toDomain(accountId)
        }
    }

    override suspend fun setSeen(email: EmailKey, seen: Boolean): AppResult<MailMutationResult> =
        mutateKeywords(email.id) { keywords ->
            keywords.toMutableSet().apply {
                if (seen) add(SEEN_KEYWORD) else remove(SEEN_KEYWORD)
            }
        }

    override suspend fun setFlagged(
        email: EmailKey,
        flagged: Boolean,
    ): AppResult<MailMutationResult> = mutateKeywords(email.id) { keywords ->
        keywords.toMutableSet().apply {
            if (flagged) add(FLAGGED_KEYWORD) else remove(FLAGGED_KEYWORD)
        }
    }

    override suspend fun moveEmail(
        email: EmailKey,
        targetMailboxIds: Set<String>,
    ): AppResult<MailMutationResult> = mutationMutex.withLock {
        val emailId = email.id
        val snapshot =
            store.emailMutationSnapshot(emailId)
                ?: return@withLock AppResult.Failure(
                    AppError.Protocol("Email $emailId is not cached"),
                )
        store.updateEmailMailboxes(emailId, targetMailboxIds)
        val result =
            requireOutbox().applyOrQueue(
                EmailMutation.Mailboxes(emailId, targetMailboxIds),
            )
        if (result is AppResult.Failure) {
            store.restoreEmailMutation(snapshot)
            return@withLock result
        }
        pendingMoveUndo = MoveUndo(snapshot)
        result.toMutationResult()
    }

    override suspend fun moveToJunk(email: EmailKey): AppResult<MailMutationResult> {
        val junk =
            findJunkMailbox(observeMailboxes().first())
                ?: return AppResult.Failure(
                    AppError.Protocol("Account has no junk mailbox"),
                )
        return moveEmail(email, setOf(junk.id))
    }

    override suspend fun destroyEmail(email: EmailKey): AppResult<MailMutationResult> =
        mutationMutex.withLock {
            val emailId = email.id
            val snapshot =
                store.emailMutationSnapshot(emailId)
                    ?: return@withLock AppResult.Failure(
                        AppError.Protocol("Email $emailId is not cached"),
                    )
            store.destroyEmail(emailId)
            val result = requireOutbox().applyOrQueue(EmailMutation.Destroy(emailId))
            if (result is AppResult.Failure) {
                store.restoreEmailMutation(snapshot)
                return@withLock result
            }
            result.toMutationResult()
        }

    override suspend fun undoLastMove(): AppResult<MailMutationResult> = mutationMutex.withLock {
        val undo =
            pendingMoveUndo
                ?: return@withLock AppResult.Failure(
                    AppError.Conflict("There is no move to undo"),
                )
        val current = store.emailMutationSnapshot(undo.snapshot.email.id)
        store.restoreEmailMutation(undo.snapshot)
        val result =
            requireOutbox().applyOrQueue(
                EmailMutation.Mailboxes(
                    undo.snapshot.email.id,
                    undo.snapshot.email.mailboxIds,
                ),
            )
        if (result is AppResult.Failure) {
            current?.let { snapshot -> store.restoreEmailMutation(snapshot) }
            return@withLock result
        }
        pendingMoveUndo = null
        result.toMutationResult()
    }

    override suspend fun flushPendingMutations(): AppResult<Unit> {
        requireOutbox().flush()
        return AppResult.Success(Unit)
    }

    override suspend fun thread(thread: ThreadKey): AppResult<EmailThread> = mailResult {
        val threadId = thread.id
        val cached = store.thread(threadId)
        if (cached != null) {
            cached.toDomain()
        } else {
            val remoteThread = remote.getThread(threadId)
            val stored = StoredThread(remoteThread.id, remoteThread.emailIds)
            store.upsertThread(stored)
            stored.toDomain()
        }
    }

    override suspend fun downloadAttachment(
        attachment: EmailAttachment,
    ): AppResult<DownloadedAttachment> = mailResult {
        val name =
            attachmentDownloadFilename(
                email = null,
                attachment = FilenameAttachment(attachment.name, attachment.type),
            )
        val bytes =
            blobCache.read(accountId, attachment.blobId)
                ?: remote
                    .downloadBlob(attachment.blobId, name, attachment.type)
                    .also { downloaded ->
                        blobCache.write(accountId, attachment.blobId, downloaded)
                    }
        DownloadedAttachment(
            name = name,
            type = attachment.type,
            bytes = bytes,
        )
    }

    private suspend fun mutateKeywords(
        emailId: String,
        transform: (Set<String>) -> Set<String>,
    ): AppResult<MailMutationResult> = mutationMutex.withLock {
        val email =
            store.email(emailId)
                ?: return@withLock AppResult.Failure(
                    AppError.Protocol("Email $emailId is not cached"),
                )
        val target = transform(email.keywords)
        store.updateEmailKeywords(emailId, target)
        val result = requireOutbox().applyOrQueue(EmailMutation.Keywords(emailId, target))
        if (result is AppResult.Failure) {
            store.updateEmailKeywords(emailId, email.keywords)
            return@withLock result
        }
        result.toMutationResult()
    }

    private fun requireOutbox(): EmailOutbox =
        checkNotNull(outbox) { "Mail mutation outbox is not configured" }
}

private data class MoveUndo(val snapshot: StoredEmailMutationSnapshot)

private fun AppResult<MutationDelivery>.toMutationResult(): AppResult<MailMutationResult> =
    when (this) {
        is AppResult.Success ->
            AppResult.Success(MailMutationResult(queued = value == MutationDelivery.QUEUED))

        is AppResult.Failure -> this
    }

private const val SEEN_KEYWORD = "\$seen"
private const val FLAGGED_KEYWORD = "\$flagged"
private const val EMAIL_COLLECTION = "Email"
private const val MAILBOX_COLLECTION = "Mailbox"
