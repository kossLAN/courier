package dev.kosslan.mail.core.data.mail

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.session.UNIFIED_INBOX_MAILBOX_ID
import dev.kosslan.mail.core.model.EmailAttachment
import dev.kosslan.mail.core.model.EmailBody
import dev.kosslan.mail.core.model.EmailKey
import dev.kosslan.mail.core.model.EmailPage
import dev.kosslan.mail.core.model.EmailSummary
import dev.kosslan.mail.core.model.EmailThread
import dev.kosslan.mail.core.model.Mailbox
import dev.kosslan.mail.core.model.MailboxRights
import dev.kosslan.mail.core.model.ThreadKey
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Every connected account's inbox presented as one mailbox.
 *
 * Reads merge each account's cached inbox; every write and every id-keyed read
 * is routed back to the account named by its [EmailKey] or [ThreadKey], so a
 * swipe lands on the server the message arrived from. Accounts are absent from
 * [sources] until their session connects.
 *
 * Merging the newest page of each account only yields a strictly ordered
 * timeline down to the older of the window edges: until the next append, the
 * tail can be missing messages from an account whose window reaches back
 * further. That is inherent to a client-side merge of independent servers.
 */
@Suppress("TooManyFunctions") // Mirrors the cohesive MailRepository surface.
internal class UnifiedMailRepository(private val sources: StateFlow<Map<String, MailRepository>>) :
    MailRepository {
    private val undoMutex = Mutex()
    private var lastMoveOwner: String? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeMailboxes(): Flow<List<Mailbox>> = sources.flatMapLatest { repositories ->
        val observed = repositories.ordered().map { (_, repository) ->
            repository.observeMailboxes()
        }
        if (observed.isEmpty()) {
            flowOf(listOf(UNIFIED_INBOX))
        } else {
            combine(observed) { emissions ->
                listOf(UNIFIED_INBOX.withTotalsFrom(emissions.toList()))
            }
        }
    }

    override suspend fun refreshMailboxes(): AppResult<Unit> = fanOut { it.refreshMailboxes() }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeEmails(mailboxId: String): Flow<EmailPage> =
        if (mailboxId != UNIFIED_INBOX_MAILBOX_ID) {
            flowOf(EMPTY_PAGE)
        } else {
            sources.flatMapLatest { repositories ->
                val observed = repositories.ordered().map { (_, repository) ->
                    repository.observeInboxPage()
                }
                if (observed.isEmpty()) {
                    flowOf(EMPTY_PAGE)
                } else {
                    combine(observed) { pages -> pages.toList().merged() }
                }
            }
        }

    override suspend fun refreshEmails(
        mailboxId: String,
        position: Int,
        limit: Int,
    ): AppResult<Unit> {
        if (mailboxId != UNIFIED_INBOX_MAILBOX_ID) return AppResult.Success(Unit)
        return fanOut { repository -> repository.refreshInbox(position, limit) }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observePendingMutationCount(): Flow<Int> = sources.flatMapLatest { repositories ->
        val observed = repositories.ordered().map { (_, repository) ->
            repository.observePendingMutationCount()
        }
        if (observed.isEmpty()) {
            flowOf(0)
        } else {
            combine(observed) { counts -> counts.sum() }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeIsOnline(): Flow<Boolean> = sources.flatMapLatest { repositories ->
        val observed = repositories.ordered().map { (_, repository) ->
            repository.observeIsOnline()
        }
        if (observed.isEmpty()) {
            flowOf(true)
        } else {
            // Any account that cannot reach its server makes the merged inbox
            // offline, because part of it can no longer be written through.
            combine(observed) { states -> states.all { online -> online } }
        }
    }

    override suspend fun setSeen(email: EmailKey, seen: Boolean): AppResult<MailMutationResult> =
        withOwner(email.localAccountId) { it.setSeen(email, seen) }

    override suspend fun setFlagged(
        email: EmailKey,
        flagged: Boolean,
    ): AppResult<MailMutationResult> = withOwner(email.localAccountId) {
        it.setFlagged(email, flagged)
    }

    /**
     * Mailbox ids are only meaningful inside one account, so every id in
     * [targetMailboxIds] must belong to the account that owns [email].
     */
    override suspend fun moveEmail(
        email: EmailKey,
        targetMailboxIds: Set<String>,
    ): AppResult<MailMutationResult> = undoMutex.withLock {
        val result = withOwner(email.localAccountId) { it.moveEmail(email, targetMailboxIds) }
        if (result is AppResult.Success) {
            lastMoveOwner = email.localAccountId
        }
        result
    }

    /** A junk move is a move like any other, so it also arms the owner's undo. */
    override suspend fun moveToJunk(email: EmailKey): AppResult<MailMutationResult> =
        undoMutex.withLock {
            val result = withOwner(email.localAccountId) { it.moveToJunk(email) }
            if (result is AppResult.Success) {
                lastMoveOwner = email.localAccountId
            }
            result
        }

    override suspend fun destroyEmail(email: EmailKey): AppResult<MailMutationResult> =
        withOwner(email.localAccountId) { it.destroyEmail(email) }

    /**
     * Undoes the move made through this repository. Each account keeps its own
     * undo, so replaying the move globally would pop another account's.
     */
    override suspend fun undoLastMove(): AppResult<MailMutationResult> = undoMutex.withLock {
        val owner =
            lastMoveOwner
                ?: return@withLock AppResult.Failure(
                    AppError.Conflict("There is no move to undo"),
                )
        val result = withOwner(owner) { it.undoLastMove() }
        if (result is AppResult.Success) {
            lastMoveOwner = null
        }
        result
    }

    override suspend fun flushPendingMutations(): AppResult<Unit> =
        fanOut { it.flushPendingMutations() }

    override suspend fun emailBody(email: EmailKey): AppResult<EmailBody> =
        withOwner(email.localAccountId) { it.emailBody(email) }

    override suspend fun thread(thread: ThreadKey): AppResult<EmailThread> =
        withOwner(thread.localAccountId) { it.thread(thread) }

    override suspend fun downloadAttachment(
        attachment: EmailAttachment,
    ): AppResult<DownloadedAttachment> =
        withOwner(attachment.localAccountId) { it.downloadAttachment(attachment) }

    private suspend fun <Value> withOwner(
        localAccountId: String,
        block: suspend (MailRepository) -> AppResult<Value>,
    ): AppResult<Value> {
        val owner =
            sources.value[localAccountId]
                ?: return AppResult.Failure(
                    AppError.Authentication("Account session is not connected"),
                )
        return block(owner)
    }

    private suspend fun fanOut(
        block: suspend (MailRepository) -> AppResult<Unit>,
    ): AppResult<Unit> {
        // Every account runs even after an earlier one fails; reporting the
        // first failure keeps one unreachable server from hiding the accounts
        // that did come back.
        val failure =
            sources.value
                .ordered()
                .map { (_, repository) -> block(repository) }
                .filterIsInstance<AppResult.Failure>()
                .firstOrNull()
        return failure ?: AppResult.Success(Unit)
    }
}

/**
 * Account order for the merged flows. Account ids are opaque, so sorting them
 * only buys determinism: the same accounts always combine in the same order.
 */
private fun Map<String, MailRepository>.ordered(): List<Pair<String, MailRepository>> =
    entries.sortedBy { it.key }.map { it.key to it.value }

/** Observes one account's cached inbox, or nothing when it has no inbox role. */
@OptIn(ExperimentalCoroutinesApi::class)
private fun MailRepository.observeInboxPage(): Flow<EmailPage> =
    observeMailboxes().flatMapLatest { mailboxes ->
        val inboxId = mailboxes.inboxId()
        if (inboxId == null) flowOf(EMPTY_PAGE) else observeEmails(inboxId)
    }

/**
 * Fetches one account's next inbox page.
 *
 * A merged list has no single cursor, so the caller's position only chooses
 * between rebuilding from the top and appending: zero rebuilds this account's
 * whole window, anything else asks for the page after the one it already
 * cached. An account whose window already reaches its server total is skipped
 * rather than asked for a page that cannot exist.
 */
private suspend fun MailRepository.refreshInbox(position: Int, limit: Int): AppResult<Unit> {
    val inboxId = observeMailboxes().first().inboxId() ?: return AppResult.Success(Unit)
    val ownPosition =
        if (position == 0) {
            0
        } else {
            observeEmails(inboxId).first().takeIf { it.emails.size < it.total }?.emails?.size
        }
    return ownPosition?.let { refreshEmails(inboxId, position = it, limit = limit) }
        ?: AppResult.Success(Unit)
}

private fun List<Mailbox>.inboxId(): String? =
    firstOrNull { mailbox -> mailbox.role.equals(INBOX_ROLE, ignoreCase = true) }?.id

/**
 * Merges every account's page.
 *
 * The total is the sum of the server totals, so `loaded < total` stays an exact
 * "some account still has unfetched messages" and load more stops only once
 * every account is exhausted. No single server query state describes a merge,
 * so it is left blank.
 */
private fun List<EmailPage>.merged(): EmailPage = EmailPage(
    emails = flatMap(EmailPage::emails).sortedWith(unifiedEmailOrder),
    queryState = "",
    total = sumOf(EmailPage::total),
)

private fun Mailbox.withTotalsFrom(accountMailboxes: List<List<Mailbox>>): Mailbox {
    val inboxes = accountMailboxes.mapNotNull { mailboxes ->
        mailboxes.firstOrNull { it.isInbox() }
    }
    return copy(
        totalEmails = inboxes.sumOf(Mailbox::totalEmails),
        unreadEmails = inboxes.sumOf(Mailbox::unreadEmails),
        totalThreads = inboxes.sumOf(Mailbox::totalThreads),
        unreadThreads = inboxes.sumOf(Mailbox::unreadThreads),
    )
}

private fun Mailbox.isInbox(): Boolean = role.equals(INBOX_ROLE, ignoreCase = true)

private val unifiedEmailOrder =
    compareByDescending<EmailSummary> { it.receivedAt }
        .thenBy { it.key.localAccountId }
        .thenBy { it.key.id }

/**
 * The one mailbox the merged inbox exposes.
 *
 * Its name is blank because user-visible text belongs in a string resource, not
 * in the data layer; the mail feature titles the screen itself. The inbox role
 * is what makes the mail screen select this mailbox by default.
 */
private val UNIFIED_INBOX = Mailbox(
    id = UNIFIED_INBOX_MAILBOX_ID,
    name = "",
    parentId = null,
    role = INBOX_ROLE,
    sortOrder = 0,
    totalEmails = 0,
    unreadEmails = 0,
    totalThreads = 0,
    unreadThreads = 0,
    myRights =
        MailboxRights(
            mayReadItems = true,
            mayAddItems = true,
            mayRemoveItems = true,
            maySetSeen = true,
            maySetKeywords = true,
        ),
    isSubscribed = true,
)

private val EMPTY_PAGE = EmailPage(emails = emptyList(), queryState = "", total = 0)
private const val INBOX_ROLE = "inbox"
