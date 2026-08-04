package dev.kosslan.mail.core.data.mail

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.common.Clock
import dev.kosslan.mail.core.data.cache.BlobCache
import dev.kosslan.mail.core.data.cache.CachedBlobEntry
import dev.kosslan.mail.core.data.outbox.Connectivity
import dev.kosslan.mail.core.data.outbox.DatabaseOutboxStorage
import dev.kosslan.mail.core.data.outbox.EmailOutbox
import dev.kosslan.mail.core.data.outbox.RemoteMutationExecutor
import dev.kosslan.mail.core.database.AccountMailStore
import dev.kosslan.mail.core.database.StoredAddressBook
import dev.kosslan.mail.core.database.StoredCalendar
import dev.kosslan.mail.core.database.StoredCalendarEvent
import dev.kosslan.mail.core.database.StoredContactCard
import dev.kosslan.mail.core.database.StoredDraft
import dev.kosslan.mail.core.database.StoredEmail
import dev.kosslan.mail.core.database.StoredEmailBody
import dev.kosslan.mail.core.database.StoredEmailMutationSnapshot
import dev.kosslan.mail.core.database.StoredEmailPage
import dev.kosslan.mail.core.database.StoredEmailQueryMembership
import dev.kosslan.mail.core.database.StoredEmailTemplate
import dev.kosslan.mail.core.database.StoredFileNode
import dev.kosslan.mail.core.database.StoredFileQuota
import dev.kosslan.mail.core.database.StoredIdentity
import dev.kosslan.mail.core.database.StoredMailbox
import dev.kosslan.mail.core.database.StoredOutboxKind
import dev.kosslan.mail.core.database.StoredOutboxOperation
import dev.kosslan.mail.core.database.StoredThread
import dev.kosslan.mail.core.jmap.EmailAddressDto
import dev.kosslan.mail.core.jmap.EmailBodyPartDto
import dev.kosslan.mail.core.jmap.EmailBodyValueDto
import dev.kosslan.mail.core.jmap.EmailDeltaResult
import dev.kosslan.mail.core.jmap.EmailDto
import dev.kosslan.mail.core.jmap.EmailGetResult
import dev.kosslan.mail.core.jmap.EmailQueryOptions
import dev.kosslan.mail.core.jmap.EmailQueryResult
import dev.kosslan.mail.core.jmap.MailboxDeltaResult
import dev.kosslan.mail.core.jmap.MailboxDto
import dev.kosslan.mail.core.jmap.MailboxGetResult
import dev.kosslan.mail.core.jmap.MailboxRightsDto
import dev.kosslan.mail.core.jmap.ProtocolException
import dev.kosslan.mail.core.jmap.ThreadDto
import dev.kosslan.mail.core.model.EmailAttachment
import dev.kosslan.mail.core.model.EmailBody
import dev.kosslan.mail.core.model.EmailKey
import dev.kosslan.mail.core.model.ThreadKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DefaultMailRepositoryTest {
    @Test
    fun `mailbox refresh maps wire snapshot into the account cache`() = runTest {
        val remote =
            FakeMailRemote(
                mailboxes =
                    MailboxGetResult(
                        list =
                            listOf(
                                MailboxDto(
                                    id = "inbox",
                                    name = "Inbox",
                                    role = "inbox",
                                    unreadEmails = 7,
                                    myRights = MailboxRightsDto(mayReadItems = true),
                                ),
                            ),
                        state = "mailbox-state",
                    ),
            )
        val repository =
            DefaultMailRepository(FakeAccountMailStore(), remote, Clock { 50 }, accountId = ACCOUNT)

        val result = repository.refreshMailboxes()
        val mailbox = repository.observeMailboxes().first().single()

        assertEquals(AppResult.Success(Unit), result)
        assertEquals("inbox", mailbox.id)
        assertEquals(7, mailbox.unreadEmails)
        assertTrue(mailbox.myRights.mayReadItems)
    }

    @Test
    fun `email refresh preserves query id order when get response is unordered`() = runTest {
        val remote =
            FakeMailRemote(
                query =
                    EmailQueryResult(
                        ids = listOf("e1", "e2"),
                        total = 12,
                        queryState = "query-state",
                        canCalculateChanges = true,
                    ),
                emails = EmailGetResult(listOf(email("e2"), email("e1")), "email-state"),
            )
        val repository =
            DefaultMailRepository(FakeAccountMailStore(), remote, Clock { 50 }, accountId = ACCOUNT)

        val result = repository.refreshEmails("inbox")
        val page = repository.observeEmails("inbox").first()

        assertEquals(AppResult.Success(Unit), result)
        assertEquals(listOf("e1", "e2"), page.emails.map { it.id })
        assertEquals("query-state", page.queryState)
        assertEquals(12, page.total)
        assertEquals(25, remote.lastQueryOptions?.limit)
    }

    @Test
    fun `email refresh at a later position appends to the cached page`() = runTest {
        val remote =
            FakeMailRemote(
                query =
                    EmailQueryResult(
                        ids = listOf("e1", "e2"),
                        total = 4,
                        queryState = "query-1",
                        canCalculateChanges = true,
                    ),
                emails = EmailGetResult(listOf(email("e1"), email("e2")), "email-1"),
            )
        val repository =
            DefaultMailRepository(FakeAccountMailStore(), remote, Clock { 50 }, accountId = ACCOUNT)
        repository.refreshEmails("inbox", position = 0, limit = 2)

        remote.query =
            EmailQueryResult(
                ids = listOf("e3", "e4"),
                total = 4,
                queryState = "query-2",
                canCalculateChanges = true,
            )
        remote.emails = EmailGetResult(listOf(email("e3"), email("e4")), "email-2")
        val result = repository.refreshEmails("inbox", position = 2, limit = 2)
        val page = repository.observeEmails("inbox").first()

        assertEquals(AppResult.Success(Unit), result)
        assertEquals(listOf("e1", "e2", "e3", "e4"), page.emails.map { it.id })
        assertEquals(4, page.total)
        assertEquals(2, remote.lastQueryOptions?.position)
    }

    @Test
    fun `full email is sanitized once and then served from cache`() = runTest {
        var now = 50L
        val store = FakeAccountMailStore()
        val remote =
            FakeMailRemote(
                fullEmail =
                    email("e1").copy(
                        htmlBody = listOf(EmailBodyPartDto(partId = "html")),
                        bodyValues =
                            mapOf(
                                "html" to
                                    EmailBodyValueDto(
                                        """<p onclick="steal()">Hello</p><script>bad()</script>""",
                                    ),
                            ),
                    ),
            )
        val repository = DefaultMailRepository(store, remote, Clock { now }, accountId = ACCOUNT)

        val first = repository.emailBody(key("e1"))
        now = 75
        val second = repository.emailBody(key("e1"))

        val body = assertInstanceOf(AppResult.Success::class.java, first).value as EmailBody
        assertEquals("<p>Hello</p>", body.sanitizedHtml)
        assertEquals(first, second)
        assertEquals(1, remote.fullEmailCalls)
        assertEquals(75, store.emailBody("e1")?.lastAccessedAtEpochMillis)
    }

    @Test
    fun `attachment download populates and reuses the account blob cache`() = runTest {
        val remote = FakeMailRemote(blobBytes = byteArrayOf(1, 2, 3))
        val cache = FakeBlobCache()
        val repository =
            DefaultMailRepository(
                store = FakeAccountMailStore(),
                remote = remote,
                clock = Clock { 50 },
                accountId = "account-1",
                blobCache = cache,
            )
        val attachment = EmailAttachment(ACCOUNT, "blob-1", "image/png", "image.png", 3, null, null)

        val first = repository.downloadAttachment(attachment)
        val second = repository.downloadAttachment(attachment)

        assertEquals(first, second)
        assertEquals(1, remote.blobCalls)
    }

    @Test
    fun `thread lookup retains server ordering and is cached`() = runTest {
        val remote = FakeMailRemote(thread = ThreadDto("t1", listOf("e2", "e1")))
        val repository =
            DefaultMailRepository(FakeAccountMailStore(), remote, Clock { 50 }, accountId = ACCOUNT)

        val first = repository.thread(threadKey("t1"))
        val second = repository.thread(threadKey("t1"))

        assertEquals(first, second)
        assertEquals(listOf("e2", "e1"), first.successValue().emailIds)
        assertEquals(1, remote.threadCalls)
    }

    @Test
    fun `email summary derives unread and flagged state from JMAP keywords`() = runTest {
        val remote =
            FakeMailRemote(
                query =
                    EmailQueryResult(listOf("e1"), 1, "q", true),
                emails =
                    EmailGetResult(
                        listOf(
                            email("e1").copy(
                                keywords = mapOf("\$seen" to false, "\$flagged" to true),
                            ),
                        ),
                        "s",
                    ),
            )
        val repository =
            DefaultMailRepository(FakeAccountMailStore(), remote, Clock { 50 }, accountId = ACCOUNT)

        repository.refreshEmails("inbox")
        val summary = repository.observeEmails("inbox").first().emails.single()

        assertTrue(summary.isUnread)
        assertTrue(summary.isFlagged)
        assertFalse("\$seen" in summary.keywords)
    }

    @Test
    fun `offline flag updates cache and persists one full-state operation`() = runTest {
        val store = FakeAccountMailStore()
        store.replaceEmailPage("inbox", 0, listOf(storedEmail("e1")), "query-1", 1)
        val repository = mutationRepository(store, FakeMailRemote(), online = false)

        val result = repository.setFlagged(key("e1"), flagged = true)

        assertTrue(result.successValue().queued)
        assertTrue(repository.observeEmails("inbox").first().emails.single().isFlagged)
        val operation = store.outboxOperations().single()
        assertEquals(StoredOutboxKind.KEYWORDS, operation.kind)
        assertEquals(setOf("\$flagged"), operation.values)
    }

    @Test
    fun `online flag reaches server immediately without queueing`() = runTest {
        val store = FakeAccountMailStore()
        val remote = FakeMailRemote()
        store.replaceEmailPage("inbox", 0, listOf(storedEmail("e1")), "query-1", 1)
        val repository = mutationRepository(store, remote, online = true)

        val result = repository.setFlagged(key("e1"), flagged = true)

        assertFalse(result.successValue().queued)
        assertEquals(listOf("e1" to setOf("\$flagged")), remote.keywordUpdates)
        assertEquals(emptyList<StoredOutboxOperation>(), store.outboxOperations())
    }

    @Test
    fun `offline move undo restores exact source position and coalesces snapshot`() = runTest {
        val store = FakeAccountMailStore()
        store.replaceEmailPage(
            "inbox",
            0,
            listOf(storedEmail("e2"), storedEmail("e1"), storedEmail("e3")),
            "query-1",
            3,
        )
        val repository = mutationRepository(store, FakeMailRemote(), online = false)

        val moved = repository.moveEmail(key("e1"), setOf("archive"))
        val afterMove = repository.observeEmails("inbox").first()
        val undone = repository.undoLastMove()
        val restored = repository.observeEmails("inbox").first()

        assertTrue(moved.successValue().queued)
        assertEquals(listOf("e2", "e3"), afterMove.emails.map { it.id })
        assertEquals(2, afterMove.total)
        assertTrue(undone.successValue().queued)
        assertEquals(listOf("e2", "e1", "e3"), restored.emails.map { it.id })
        assertEquals(3, restored.total)
        val operation = store.outboxOperations().single()
        assertEquals(StoredOutboxKind.MAILBOXES, operation.kind)
        assertEquals(setOf("inbox"), operation.values)
    }

    @Test
    fun `non-transient move failure restores exact source position`() = runTest {
        val store = FakeAccountMailStore()
        val remote = FakeMailRemote().apply { mutationFailure = ProtocolException("rejected") }
        store.replaceEmailPage(
            "inbox",
            0,
            listOf(storedEmail("e2"), storedEmail("e1"), storedEmail("e3")),
            "query-1",
            3,
        )
        val repository = mutationRepository(store, remote, online = true)

        val result = repository.moveEmail(key("e1"), setOf("archive"))
        val restored = repository.observeEmails("inbox").first()

        assertInstanceOf(AppResult.Failure::class.java, result)
        assertEquals(listOf("e2", "e1", "e3"), restored.emails.map { it.id })
        assertEquals(3, restored.total)
        assertEquals(setOf("inbox"), store.email("e1")?.mailboxIds)
    }

    @Test
    fun `junk move resolves the owning account's junk mailbox by role`() = runTest {
        val store = FakeAccountMailStore()
        store.replaceMailboxes(
            listOf(
                storedMailbox("inbox", "Inbox", role = "inbox"),
                storedMailbox("junk-1", "Spam", role = "junk"),
            ),
        )
        store.replaceEmailPage("inbox", 0, listOf(storedEmail("e1")), "query-1", 1)
        val repository = mutationRepository(store, FakeMailRemote(), online = false)

        val result = repository.moveToJunk(key("e1"))

        assertTrue(result.successValue().queued)
        assertEquals(setOf("junk-1"), store.email("e1")?.mailboxIds)
    }

    @Test
    fun `junk move without a junk mailbox fails and leaves the cache untouched`() = runTest {
        val store = FakeAccountMailStore()
        store.replaceMailboxes(listOf(storedMailbox("inbox", "Inbox", role = "inbox")))
        store.replaceEmailPage("inbox", 0, listOf(storedEmail("e1")), "query-1", 1)
        val repository = mutationRepository(store, FakeMailRemote(), online = false)

        val result = repository.moveToJunk(key("e1"))

        assertInstanceOf(AppResult.Failure::class.java, result)
        assertEquals(setOf("inbox"), store.email("e1")?.mailboxIds)
        assertEquals(emptyList<StoredOutboxOperation>(), store.outboxOperations())
    }

    @Test
    fun `destroy writes Room first and rolls back a rejected request`() = runTest {
        val store = FakeAccountMailStore()
        val body =
            StoredEmailBody("e1", "{}", null, "Body", 1, 1)
        store.replaceEmailPage("inbox", 0, listOf(storedEmail("e1")), "query-1", 1)
        store.upsertEmailBody(body)
        val remote =
            FakeMailRemote().apply {
                destroyObserver = { id -> assertEquals(null, store.email(id)) }
                mutationFailure = ProtocolException("rejected")
            }
        val repository = mutationRepository(store, remote, online = true)

        val result = repository.destroyEmail(key("e1"))

        assertInstanceOf(AppResult.Failure::class.java, result)
        assertEquals(storedEmail("e1"), store.email("e1"))
        assertEquals(body, store.emailBody("e1"))
        assertEquals(listOf("e1"), store.observeEmailPage("inbox").first().emails.map { it.id })
    }

    @Test
    fun `offline destroy removes cache and persists terminal operation`() = runTest {
        val store = FakeAccountMailStore()
        store.replaceEmailPage("inbox", 0, listOf(storedEmail("e1")), "query-1", 1)
        val repository = mutationRepository(store, FakeMailRemote(), online = false)

        val result = repository.destroyEmail(key("e1"))

        assertTrue(result.successValue().queued)
        assertEquals(null, store.email("e1"))
        assertEquals(
            emptyList<dev.kosslan.mail.core.model.EmailSummary>(),
            repository.observeEmails("inbox").first().emails,
        )
        assertEquals(StoredOutboxKind.DESTROY, store.outboxOperations().single().kind)
    }

    private fun email(id: String): EmailDto = EmailDto(
        id = id,
        threadId = "thread-$id",
        mailboxIds = mapOf("inbox" to true),
        keywords = emptyMap(),
        size = 123,
        receivedAt = "2026-05-30T12:00:00Z",
        from = listOf(EmailAddressDto("Alice", "alice@example.com")),
        to = listOf(EmailAddressDto(null, "person@example.com")),
        subject = "Subject $id",
        preview = "Preview",
    )
}

private class FakeMailRemote(
    private val mailboxes: MailboxGetResult = MailboxGetResult(emptyList(), "m"),
    var query: EmailQueryResult = EmailQueryResult(emptyList(), 0, "q", true),
    var emails: EmailGetResult = EmailGetResult(emptyList(), "e"),
    private val fullEmail: EmailDto? = null,
    private val thread: ThreadDto = ThreadDto("thread", emptyList()),
    private val blobBytes: ByteArray = ByteArray(0),
) : MailRemoteDataSource {
    var lastQueryOptions: EmailQueryOptions? = null
    var fullEmailCalls: Int = 0
    var threadCalls: Int = 0
    var blobCalls: Int = 0
    var mutationFailure: ProtocolException? = null
    var destroyObserver: (suspend (String) -> Unit)? = null
    val keywordUpdates = mutableListOf<Pair<String, Set<String>>>()
    val mailboxUpdates = mutableListOf<Pair<String, Set<String>>>()
    val destroyedIds = mutableListOf<String>()

    override suspend fun getMailboxes(): MailboxGetResult = mailboxes

    override suspend fun syncMailboxDeltas(sinceState: String): MailboxDeltaResult? = null

    override suspend fun queryEmails(
        mailboxId: String,
        options: EmailQueryOptions,
    ): EmailQueryResult {
        lastQueryOptions = options
        return query
    }

    override suspend fun getEmails(ids: List<String>): EmailGetResult = emails

    override suspend fun syncEmailDeltas(
        mailboxId: String,
        sinceQueryState: String,
        sinceEmailState: String?,
    ): EmailDeltaResult? = null

    override suspend fun setKeywords(emailId: String, keywords: Set<String>) {
        mutationFailure?.let { throw it }
        keywordUpdates += emailId to keywords
    }

    override suspend fun setMailboxes(emailId: String, mailboxIds: Set<String>) {
        mutationFailure?.let { throw it }
        mailboxUpdates += emailId to mailboxIds
    }

    override suspend fun destroyEmail(emailId: String) {
        destroyObserver?.invoke(emailId)
        mutationFailure?.let { throw it }
        destroyedIds += emailId
    }

    override suspend fun getFullEmail(id: String): EmailDto {
        fullEmailCalls += 1
        return checkNotNull(fullEmail)
    }

    override suspend fun getThread(threadId: String): ThreadDto {
        threadCalls += 1
        return thread
    }

    override suspend fun downloadBlob(blobId: String, name: String, type: String): ByteArray {
        blobCalls += 1
        return blobBytes
    }
}

private class FakeBlobCache : BlobCache {
    private val values = mutableMapOf<Pair<String, String>, ByteArray>()

    override suspend fun read(accountId: String, blobId: String): ByteArray? =
        values[accountId to blobId]

    override suspend fun write(accountId: String, blobId: String, bytes: ByteArray) {
        values[accountId to blobId] = bytes
    }

    override suspend fun entries(accountId: String): List<CachedBlobEntry> = emptyList()

    override suspend fun delete(entry: CachedBlobEntry) = Unit
}

private class FakeAccountMailStore : AccountMailStore {
    private val mailboxes = MutableStateFlow<List<StoredMailbox>>(emptyList())
    private val pages = mutableMapOf<String, MutableStateFlow<StoredEmailPage>>()
    private val emails = mutableMapOf<String, StoredEmail>()
    private val bodies = mutableMapOf<String, StoredEmailBody>()
    private val threads = mutableMapOf<String, StoredThread>()
    private val syncStates = mutableMapOf<String, String>()
    private var outbox = emptyList<StoredOutboxOperation>()

    override fun observeMailboxes(): Flow<List<StoredMailbox>> = mailboxes

    override suspend fun replaceMailboxes(mailboxes: List<StoredMailbox>) {
        this.mailboxes.value = mailboxes
    }

    override fun observeEmailPage(mailboxId: String): Flow<StoredEmailPage> =
        pages.getOrPut(mailboxId) {
            MutableStateFlow(StoredEmailPage(emptyList(), "", 0))
        }

    override suspend fun replaceEmailPage(
        mailboxId: String,
        position: Int,
        emails: List<StoredEmail>,
        queryState: String,
        total: Int,
    ) {
        this.emails.putAll(emails.associateBy(StoredEmail::id))
        val page =
            pages.getOrPut(mailboxId) {
                MutableStateFlow(StoredEmailPage(emptyList(), "", 0))
            }
        // Mirrors EmailQueryDao.replacePage: position zero wipes the query,
        // a later position replaces only the overwritten ordinal range.
        val current = if (position == 0) emptyList() else page.value.emails
        val merged = current.take(position) + emails + current.drop(position + emails.size)
        page.value = StoredEmailPage(merged.take(total), queryState, total)
    }

    override suspend fun email(id: String): StoredEmail? = emails[id]

    override suspend fun emailMutationSnapshot(emailId: String): StoredEmailMutationSnapshot? {
        val email = emails[emailId] ?: return null
        val memberships =
            pages.mapNotNull { (mailboxId, page) ->
                val ordinal = page.value.emails.indexOfFirst { it.id == emailId }
                if (ordinal < 0) {
                    null
                } else {
                    StoredEmailQueryMembership(
                        mailboxId = mailboxId,
                        ordinal = ordinal,
                        queryState = page.value.queryState,
                        total = page.value.total,
                    )
                }
            }
        return StoredEmailMutationSnapshot(email, bodies[emailId], memberships)
    }

    override suspend fun restoreEmailMutation(snapshot: StoredEmailMutationSnapshot) {
        emails[snapshot.email.id] = snapshot.email
        snapshot.body?.let { body -> bodies[body.emailId] = body }
        snapshot.queryMemberships.forEach { membership ->
            val page =
                pages.getOrPut(membership.mailboxId) {
                    MutableStateFlow(StoredEmailPage(emptyList(), "", 0))
                }
            val restored = page.value.emails.toMutableList()
            restored.removeAll { it.id == snapshot.email.id }
            restored.add(membership.ordinal.coerceAtMost(restored.size), snapshot.email)
            page.value =
                StoredEmailPage(restored, membership.queryState, membership.total)
        }
    }

    override suspend fun upsertEmailBody(body: StoredEmailBody) {
        bodies[body.emailId] = body
    }

    override suspend fun emailBody(emailId: String): StoredEmailBody? = bodies[emailId]

    override suspend fun upsertThread(thread: StoredThread) {
        threads[thread.id] = thread
    }

    override suspend fun thread(id: String): StoredThread? = threads[id]

    override suspend fun updateEmailKeywords(emailId: String, keywords: Set<String>) {
        val updated = requireNotNull(emails[emailId]).copy(keywords = keywords)
        emails[emailId] = updated
        pages.values.forEach { page ->
            page.value =
                page.value.copy(
                    emails =
                        page.value.emails.map { email ->
                            if (email.id == emailId) updated else email
                        },
                )
        }
    }

    override suspend fun updateEmailMailboxes(emailId: String, mailboxIds: Set<String>) {
        val updated = requireNotNull(emails[emailId]).copy(mailboxIds = mailboxIds)
        emails[emailId] = updated
        pages.forEach { (mailboxId, page) ->
            val contained = page.value.emails.any { it.id == emailId }
            page.value =
                if (contained && mailboxId !in mailboxIds) {
                    page.value.copy(
                        emails = page.value.emails.filterNot { it.id == emailId },
                        total = (page.value.total - 1).coerceAtLeast(0),
                    )
                } else {
                    page.value.copy(
                        emails =
                            page.value.emails.map { email ->
                                if (email.id == emailId) updated else email
                            },
                    )
                }
        }
    }

    override suspend fun destroyEmail(emailId: String) {
        emails.remove(emailId)
        bodies.remove(emailId)
        pages.values.forEach { page ->
            val contained = page.value.emails.any { it.id == emailId }
            if (contained) {
                page.value =
                    page.value.copy(
                        emails = page.value.emails.filterNot { it.id == emailId },
                        total = (page.value.total - 1).coerceAtLeast(0),
                    )
            }
        }
    }

    override suspend fun syncState(collection: String): String? = syncStates[collection]

    override suspend fun setSyncState(collection: String, state: String) {
        syncStates[collection] = state
    }

    override suspend fun outboxOperations(): List<StoredOutboxOperation> = outbox

    override suspend fun replaceOutboxOperations(operations: List<StoredOutboxOperation>) {
        outbox = operations
    }

    override fun observeOutboxCount(): Flow<Int> = MutableStateFlow(outbox.size)

    override fun observeDrafts(): Flow<List<StoredDraft>> = MutableStateFlow(emptyList())

    override suspend fun draft(id: String): StoredDraft? = null

    override suspend fun pendingDrafts(): List<StoredDraft> = emptyList()

    override suspend fun upsertDraft(draft: StoredDraft) = Unit

    override suspend fun deleteDraft(id: String) = Unit

    override fun observeIdentities(): Flow<List<StoredIdentity>> = MutableStateFlow(emptyList())

    override suspend fun replaceIdentities(identities: List<StoredIdentity>) = Unit

    override fun observeEmailTemplates(): Flow<List<StoredEmailTemplate>> =
        MutableStateFlow(emptyList())

    override suspend fun upsertEmailTemplate(template: StoredEmailTemplate) = Unit

    override suspend fun deleteEmailTemplate(id: String) = Unit

    override suspend fun markEmailNotified(emailId: String, notifiedAtEpochMillis: Long): Boolean =
        true

    override suspend fun pruneNotifiedEmails(beforeEpochMillis: Long) = Unit

    override fun observeCalendars(): Flow<List<StoredCalendar>> = MutableStateFlow(emptyList())

    override suspend fun replaceCalendars(accountId: String, calendars: List<StoredCalendar>) = Unit

    override fun observeCalendarEvents(): Flow<List<StoredCalendarEvent>> =
        MutableStateFlow(emptyList())

    override suspend fun calendarEvent(accountId: String, id: String): StoredCalendarEvent? = null

    override suspend fun replaceCalendarEvents(
        accountId: String,
        events: List<StoredCalendarEvent>,
    ) = Unit

    override suspend fun upsertCalendarEvent(event: StoredCalendarEvent) = Unit

    override suspend fun deleteCalendarEvent(accountId: String, id: String) = Unit

    override fun observeContactCards(): Flow<List<StoredContactCard>> =
        MutableStateFlow(emptyList())

    override fun observeAddressBooks(): Flow<List<StoredAddressBook>> =
        MutableStateFlow(emptyList())

    override suspend fun replaceAddressBooks(
        accountId: String,
        addressBooks: List<StoredAddressBook>,
    ) = Unit

    override suspend fun replaceContactCards(accountId: String, cards: List<StoredContactCard>) =
        Unit

    override suspend fun upsertContactCard(card: StoredContactCard) = Unit

    override suspend fun deleteContactCards(accountId: String, ids: Set<String>) = Unit

    override fun observeFileNodes(): Flow<List<StoredFileNode>> = MutableStateFlow(emptyList())

    override suspend fun replaceFileNodes(nodes: List<StoredFileNode>) = Unit

    override suspend fun upsertFileNode(node: StoredFileNode) = Unit

    override suspend fun deleteFileNodes(accountId: String, ids: Set<String>) = Unit

    override fun observeFileQuotas(): Flow<List<StoredFileQuota>> = MutableStateFlow(emptyList())

    override suspend fun replaceFileQuotas(accountId: String, quotas: List<StoredFileQuota>) = Unit

    override fun close() = Unit
}

private fun <Value> AppResult<Value>.successValue(): Value =
    (this as AppResult.Success<Value>).value

private fun mutationRepository(
    store: AccountMailStore,
    remote: MailRemoteDataSource,
    online: Boolean,
): DefaultMailRepository {
    var nextId = 0
    val outbox =
        EmailOutbox(
            storage = DatabaseOutboxStorage(store),
            remote = RemoteMutationExecutor(remote),
            connectivity = Connectivity { online },
            clock = Clock { 100 },
            idFactory = { "op-${nextId++}" },
        )
    return DefaultMailRepository(store, remote, Clock { 100 }, outbox, accountId = ACCOUNT)
}

private fun storedEmail(id: String): StoredEmail = StoredEmail(
    id = id,
    threadId = "thread-$id",
    mailboxIds = setOf("inbox"),
    keywords = emptySet(),
    size = 123,
    receivedAtEpochMillis = 1_700_000_000_000,
    senderName = "Alice",
    senderEmail = "alice@example.com",
    recipients = listOf("person@example.com"),
    subject = "Subject $id",
    preview = "Preview",
    hasAttachment = false,
)

private fun storedMailbox(id: String, name: String, role: String?): StoredMailbox = StoredMailbox(
    id = id,
    name = name,
    parentId = null,
    role = role,
    sortOrder = 0,
    totalEmails = 0,
    unreadEmails = 0,
    totalThreads = 0,
    unreadThreads = 0,
    mayReadItems = true,
    mayAddItems = true,
    mayRemoveItems = true,
    maySetSeen = true,
    maySetKeywords = true,
    mayCreateChild = false,
    mayRename = false,
    mayDelete = false,
    maySubmit = false,
    isSubscribed = true,
)

private fun key(id: String): EmailKey = EmailKey(ACCOUNT, id)

private fun threadKey(id: String): ThreadKey = ThreadKey(ACCOUNT, id)

private const val ACCOUNT: String = "person@example.com@mail.example.com"
