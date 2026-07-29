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
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class NotificationMailFetcherTest {
    @Test
    fun `queries the newest unseen inbox email and claims it once`() = runTest {
        val source = FakeNotificationMailSource()
        val dedupe = FakeNotificationDedupe()
        val fetcher = NotificationMailFetcher(source, dedupe, Clock { NOW }, ACCOUNT)

        val first = fetcher.fetchAndClaim()
        val second = fetcher.fetchAndClaim()

        assertEquals("email-1", (first as AppResult.Success).value?.id)
        assertNull((second as AppResult.Success).value)
        assertEquals("inbox-1", source.queriedMailboxId)
        assertEquals(1, source.queryOptions?.limit)
        assertEquals(
            EmailFilter.Condition(notKeyword = "\$seen"),
            source.queryOptions?.filter,
        )
    }

    @Test
    fun `returns no notification when the account has no inbox`() = runTest {
        val source = FakeNotificationMailSource(mailboxes = emptyList())
        val fetcher =
            NotificationMailFetcher(source, FakeNotificationDedupe(), Clock { NOW }, ACCOUNT)

        val result = fetcher.fetchAndClaim()

        assertNull((result as AppResult.Success).value)
    }
}

private class FakeNotificationMailSource(
    private val mailboxes: List<MailboxDto> =
        listOf(MailboxDto(id = "inbox-1", name = "Inbox", role = "inbox")),
) : NotificationMailSource {
    var queriedMailboxId: String? = null
    var queryOptions: EmailQueryOptions? = null

    override suspend fun mailboxes(): MailboxGetResult = MailboxGetResult(mailboxes, "state-1")

    override suspend fun query(mailboxId: String, options: EmailQueryOptions): EmailQueryResult {
        queriedMailboxId = mailboxId
        queryOptions = options
        return EmailQueryResult(listOf("email-1"), 1, "query-1", true)
    }

    override suspend fun emails(ids: List<String>): EmailGetResult =
        EmailGetResult(listOf(email()), "email-state-1")
}

private class FakeNotificationDedupe : NotificationDedupe {
    private val claimed = mutableSetOf<String>()

    override suspend fun claim(emailId: String, notifiedAtEpochMillis: Long): Boolean =
        claimed.add(emailId)

    override suspend fun prune(beforeEpochMillis: Long) = Unit
}

private fun email(): EmailDto = EmailDto(
    id = "email-1",
    threadId = "thread-1",
    mailboxIds = mapOf("inbox-1" to true),
    keywords = emptyMap(),
    size = 100,
    receivedAt = "2023-11-14T22:13:20Z",
    from = listOf(EmailAddressDto("Alice", "alice@example.com")),
    to = listOf(EmailAddressDto(null, "person@example.com")),
    subject = "Hello",
    preview = "Preview",
)

private const val NOW = 1_700_000_000_000L
private const val ACCOUNT = "person@example.com@mail.example.com"
