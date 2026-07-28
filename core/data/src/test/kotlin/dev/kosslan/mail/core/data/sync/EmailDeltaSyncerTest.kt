package dev.kosslan.mail.core.data.sync

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.database.StoredEmail
import dev.kosslan.mail.core.database.StoredEmailPage
import dev.kosslan.mail.core.jmap.EmailDeltaResult
import dev.kosslan.mail.core.jmap.EmailDto
import dev.kosslan.mail.core.jmap.EmailGetResult
import dev.kosslan.mail.core.jmap.EmailQueryChange
import dev.kosslan.mail.core.jmap.EmailQueryOptions
import dev.kosslan.mail.core.jmap.EmailQueryResult
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class EmailDeltaSyncerTest {
    private lateinit var store: FakeEmailSyncStore
    private lateinit var remote: FakeEmailSyncRemote
    private lateinit var syncer: EmailDeltaSyncer

    @BeforeEach
    fun setUp() {
        store = FakeEmailSyncStore()
        remote = FakeEmailSyncRemote()
        syncer = EmailDeltaSyncer(store, remote)
    }

    @Test
    fun `incremental refresh diffs against the cached base window`() = runTest {
        store.page = page(listOf(storedEmail("e1"), storedEmail("e2")), total = 2)
        store.emailState = "email-1"
        remote.delta =
            EmailDeltaResult(
                oldQueryState = "query-1",
                newQueryState = "query-2",
                total = 2,
                removed = listOf("e1"),
                added = listOf(EmailQueryChange("e3", 0)),
                changedEmails = listOf(emailDto("e3"), emailDto("e2", subject = "Updated")),
                destroyed = emptyList(),
                newEmailState = "email-2",
            )

        val result = syncer.sync("inbox", limit = 25)

        assertFalse(result.successValue().fullRebuild)
        assertEquals(listOf("e3", "e2"), store.page.emails.map(StoredEmail::id))
        assertEquals("Updated", store.page.emails.last().subject)
        assertEquals("query-2", store.page.queryState)
        assertEquals("email-2", store.emailState)
        assertEquals(0, remote.fullQueryCount)
    }

    @Test
    fun `falls back to a full re-query when the snapshot window is incomplete`() = runTest {
        store.page = page(listOf(storedEmail("e2")), total = 50)
        store.emailState = "email-1"
        remote.fullQuery =
            EmailQueryResult(
                ids = listOf("e1", "e2"),
                total = 50,
                queryState = "query-new",
                canCalculateChanges = true,
            )
        remote.fullGet =
            EmailGetResult(
                list = listOf(emailDto("e1"), emailDto("e2")),
                state = "email-2",
            )

        val result = syncer.sync("inbox", limit = 25)

        assertTrue(result.successValue().fullRebuild)
        assertEquals(0, remote.deltaCount)
        assertEquals(listOf("e1", "e2"), store.page.emails.map(StoredEmail::id))
        assertEquals("query-new", store.page.queryState)
    }

    @Test
    fun `emailQueryChanges cannotCalculateChanges falls back to full query`() = runTest {
        store.page = page(listOf(storedEmail("e1")), total = 1)
        store.emailState = "email-1"
        remote.delta = null
        remote.fullQuery =
            EmailQueryResult(
                ids = listOf("e2"),
                total = 1,
                queryState = "query-new",
                canCalculateChanges = true,
            )
        remote.fullGet = EmailGetResult(listOf(emailDto("e2")), "email-2")

        val result = syncer.sync("inbox", limit = 25)

        assertTrue(result.successValue().fullRebuild)
        assertEquals(1, remote.deltaCount)
        assertEquals(listOf("e2"), store.page.emails.map(StoredEmail::id))
    }

    @Test
    fun `added ids splice at server indices and the visible window stays capped`() = runTest {
        store.page =
            page(
                listOf(storedEmail("e1"), storedEmail("e2"), storedEmail("e3")),
                total = 3,
            )
        store.emailState = "email-1"
        remote.delta =
            EmailDeltaResult(
                oldQueryState = "query-1",
                newQueryState = "query-2",
                total = 5,
                removed = emptyList(),
                added =
                    listOf(
                        EmailQueryChange("e4", 2),
                        EmailQueryChange("e5", 0),
                    ),
                changedEmails = listOf(emailDto("e4"), emailDto("e5")),
                destroyed = emptyList(),
                newEmailState = "email-2",
            )

        syncer.sync("inbox", limit = 3)

        assertEquals(listOf("e5", "e1", "e4"), store.page.emails.map(StoredEmail::id))
    }

    @Test
    fun `delta sync keeps a window deepened by loading more pages`() = runTest {
        store.page = page((1..30).map { storedEmail("e$it") }, total = 60)
        store.emailState = "email-1"
        remote.delta =
            EmailDeltaResult(
                oldQueryState = "query-1",
                newQueryState = "query-2",
                total = 61,
                removed = emptyList(),
                added = listOf(EmailQueryChange("new", 0)),
                changedEmails = listOf(emailDto("new")),
                destroyed = emptyList(),
                newEmailState = "email-2",
            )

        val result = syncer.sync("inbox", limit = 25)

        assertFalse(result.successValue().fullRebuild)
        assertEquals(30, store.page.emails.size)
        assertEquals("new", store.page.emails.first().id)
    }

    @Test
    fun `full rebuild re-queries the deepened window instead of the default`() = runTest {
        store.page = page((1..30).map { storedEmail("e$it") }, total = 60, queryState = "")
        remote.fullQuery =
            EmailQueryResult(
                ids = listOf("e1"),
                total = 60,
                queryState = "query-new",
                canCalculateChanges = true,
            )
        remote.fullGet = EmailGetResult(listOf(emailDto("e1")), "email-2")

        val result = syncer.sync("inbox", limit = 25)

        assertTrue(result.successValue().fullRebuild)
        assertEquals(30, remote.lastQueryOptions?.limit)
    }
}

private class FakeEmailSyncStore : EmailSyncStore {
    var page: StoredEmailPage = page(emptyList(), 0, queryState = "")
    var emailState: String? = null

    override suspend fun page(mailboxId: String): StoredEmailPage = page

    override suspend fun replacePage(mailboxId: String, page: StoredEmailPage) {
        this.page = page
    }

    override suspend fun emailState(): String? = emailState

    override suspend fun setEmailState(state: String) {
        emailState = state
    }
}

private class FakeEmailSyncRemote : EmailSyncRemote {
    var delta: EmailDeltaResult? = null
    var fullQuery: EmailQueryResult =
        EmailQueryResult(emptyList(), 0, "query-full", canCalculateChanges = true)
    var fullGet: EmailGetResult = EmailGetResult(emptyList(), "email-full")
    var deltaCount = 0
    var fullQueryCount = 0
    var lastQueryOptions: EmailQueryOptions? = null

    override suspend fun deltas(
        mailboxId: String,
        sinceQueryState: String,
        sinceEmailState: String?,
    ): EmailDeltaResult? {
        deltaCount += 1
        return delta
    }

    override suspend fun query(mailboxId: String, options: EmailQueryOptions): EmailQueryResult {
        fullQueryCount += 1
        lastQueryOptions = options
        return fullQuery
    }

    override suspend fun get(ids: List<String>): EmailGetResult = fullGet
}

private fun page(
    emails: List<StoredEmail>,
    total: Int,
    queryState: String = "query-1",
): StoredEmailPage = StoredEmailPage(emails, queryState, total)

private fun storedEmail(id: String, subject: String = id): StoredEmail = StoredEmail(
    id = id,
    threadId = "thread-$id",
    mailboxIds = setOf("inbox"),
    keywords = emptySet(),
    size = 100,
    receivedAtEpochMillis = 1_700_000_000_000,
    senderName = "Alice",
    senderEmail = "alice@example.com",
    recipients = emptyList(),
    subject = subject,
    preview = null,
    hasAttachment = false,
)

private fun emailDto(id: String, subject: String = id): EmailDto = EmailDto(
    id = id,
    threadId = "thread-$id",
    mailboxIds = mapOf("inbox" to true),
    keywords = emptyMap(),
    size = 100,
    receivedAt = "2026-07-23T15:00:00Z",
    subject = subject,
)

private fun <Value> AppResult<Value>.successValue(): Value {
    assertTrue(this is AppResult.Success)
    return (this as AppResult.Success).value
}
