package dev.kosslan.mail.core.data.push

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.common.Clock
import dev.kosslan.mail.core.jmap.EmailAddressDto
import dev.kosslan.mail.core.jmap.EmailDto
import dev.kosslan.mail.core.jmap.EmailFilter
import dev.kosslan.mail.core.jmap.EmailGetResult
import dev.kosslan.mail.core.jmap.EmailQueryOptions
import dev.kosslan.mail.core.jmap.EmailQueryResult
import dev.kosslan.mail.core.jmap.MailboxDto
import dev.kosslan.mail.core.jmap.MailboxGetResult
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class NotificationMailFetcherTest {
    @Test
    fun `queries unseen inbox mail and claims each message once`() = runTest {
        val source = FakeNotificationMailSource()
        val dedupe = FakeNotificationDedupe()
        val fetcher = NotificationMailFetcher(source, dedupe, Clock { NOW }, ACCOUNT)

        val first = fetcher.fetchAndClaim()
        val second = fetcher.fetchAndClaim()

        assertEquals(listOf("email-1"), (first as AppResult.Success).value.map { it.id })
        assertTrue((second as AppResult.Success).value.isEmpty())
        assertEquals("inbox-1", source.queriedMailboxId)
        assertEquals(
            EmailFilter.Condition(notKeyword = "\$seen"),
            source.queryOptions?.filter,
        )
    }

    @Test
    fun `announces a batch of arrivals in the order they were received`() = runTest {
        // The JMAP query sorts newest first, so the fetcher has to invert it.
        val source =
            FakeNotificationMailSource(
                emails =
                    listOf(
                        email(id = "email-3", receivedAt = "2023-11-14T22:13:00Z"),
                        email(id = "email-2", receivedAt = "2023-11-14T22:12:00Z"),
                        email(id = "email-1", receivedAt = "2023-11-14T22:11:00Z"),
                    ),
            )
        val fetcher =
            NotificationMailFetcher(source, FakeNotificationDedupe(), Clock { NOW }, ACCOUNT)

        val result = fetcher.fetchAndClaim()

        assertEquals(
            listOf("email-1", "email-2", "email-3"),
            (result as AppResult.Success).value.map { it.id },
        )
    }

    @Test
    fun `claims but never announces mail that arrived before the notification window`() = runTest {
        val source =
            FakeNotificationMailSource(
                emails = listOf(email(id = "email-old", receivedAt = "2023-11-01T22:13:20Z")),
            )
        val dedupe = FakeNotificationDedupe()
        val fetcher = NotificationMailFetcher(source, dedupe, Clock { NOW }, ACCOUNT)

        val result = fetcher.fetchAndClaim()

        assertTrue((result as AppResult.Success).value.isEmpty())
        // Claimed, so a later check cannot resurrect a stale backlog as new mail.
        assertEquals(setOf("email-old"), dedupe.claimed)
    }

    @Test
    fun `returns no notification when the account has no inbox`() = runTest {
        val source = FakeNotificationMailSource(mailboxes = emptyList())
        val fetcher =
            NotificationMailFetcher(source, FakeNotificationDedupe(), Clock { NOW }, ACCOUNT)

        val result = fetcher.fetchAndClaim()

        assertTrue((result as AppResult.Success).value.isEmpty())
    }

    @Test
    fun `returns no notification when the inbox holds nothing unseen`() = runTest {
        val source = FakeNotificationMailSource(emails = emptyList())
        val fetcher =
            NotificationMailFetcher(source, FakeNotificationDedupe(), Clock { NOW }, ACCOUNT)

        val result = fetcher.fetchAndClaim()

        assertTrue((result as AppResult.Success).value.isEmpty())
    }
}

private class FakeNotificationMailSource(
    private val mailboxes: List<MailboxDto> =
        listOf(MailboxDto(id = "inbox-1", name = "Inbox", role = "inbox")),
    private val emails: List<EmailDto> = listOf(email()),
) : NotificationMailSource {
    var queriedMailboxId: String? = null
    var queryOptions: EmailQueryOptions? = null

    override suspend fun mailboxes(): MailboxGetResult = MailboxGetResult(mailboxes, "state-1")

    override suspend fun query(mailboxId: String, options: EmailQueryOptions): EmailQueryResult {
        queriedMailboxId = mailboxId
        queryOptions = options
        return EmailQueryResult(emails.map(EmailDto::id), emails.size, "query-1", true)
    }

    override suspend fun emails(ids: List<String>): EmailGetResult =
        EmailGetResult(emails.filter { it.id in ids }, "email-state-1")
}

private class FakeNotificationDedupe : NotificationDedupe {
    val claimed = mutableSetOf<String>()

    override suspend fun claim(emailId: String, notifiedAtEpochMillis: Long): Boolean =
        claimed.add(emailId)

    override suspend fun prune(beforeEpochMillis: Long) = Unit
}

private fun email(id: String = "email-1", receivedAt: String = "2023-11-14T22:13:20Z"): EmailDto =
    EmailDto(
        id = id,
        threadId = "thread-1",
        mailboxIds = mapOf("inbox-1" to true),
        keywords = emptyMap(),
        size = 100,
        receivedAt = receivedAt,
        from = listOf(EmailAddressDto("Alice", "alice@example.com")),
        to = listOf(EmailAddressDto(null, "person@example.com")),
        subject = "Hello",
        preview = "Preview",
    )

private const val NOW = 1_700_000_000_000L
private const val ACCOUNT = "person@example.com@mail.example.com"
