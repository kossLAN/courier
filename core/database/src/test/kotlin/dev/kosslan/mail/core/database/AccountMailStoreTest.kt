package dev.kosslan.mail.core.database

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AccountMailStoreTest {
    private val database =
        MailDatabase.inMemory(ApplicationProvider.getApplicationContext<Context>())
    private val store: AccountMailStore = RoomAccountMailStore(database)

    @After
    fun tearDown() {
        store.close()
    }

    @Test
    fun `replaces and observes mailbox snapshot`() = runTest {
        store.replaceMailboxes(
            listOf(
                mailbox("inbox", "Inbox", 3),
                mailbox("sent", "Sent", 0),
            ),
        )

        val result = store.observeMailboxes().first()

        assertEquals(listOf("inbox", "sent"), result.map(StoredMailbox::id))
        assertEquals(3, result.first().unreadEmails)
    }

    @Test
    fun `replaces a query page atomically in server order`() = runTest {
        store.replaceEmailPage(
            mailboxId = "inbox",
            position = 0,
            emails = listOf(email("e1"), email("e2")),
            queryState = "query-1",
            total = 2,
        )
        store.replaceEmailPage(
            mailboxId = "inbox",
            position = 0,
            emails = listOf(email("e2"), email("e3")),
            queryState = "query-2",
            total = 2,
        )

        val page = store.observeEmailPage("inbox").first()

        assertEquals(listOf("e2", "e3"), page.emails.map(StoredEmail::id))
        assertEquals("query-2", page.queryState)
        assertEquals(2, page.total)
    }

    @Test
    fun `preserves query state for an empty mailbox`() = runTest {
        store.replaceEmailPage(
            mailboxId = "empty",
            position = 0,
            emails = emptyList(),
            queryState = "empty-query",
            total = 0,
        )

        val page = store.observeEmailPage("empty").first()

        assertEquals(emptyList<StoredEmail>(), page.emails)
        assertEquals("empty-query", page.queryState)
        assertEquals(0, page.total)
    }

    @Test
    fun `stores renderable body and ordered thread ids`() = runTest {
        val body =
            StoredEmailBody(
                emailId = "e1",
                payloadJson = """{"id":"e1"}""",
                sanitizedHtml = "<p>Body</p>",
                plainText = "Body",
                cachedAtEpochMillis = 100,
                lastAccessedAtEpochMillis = 200,
            )
        val thread = StoredThread(id = "t1", emailIds = listOf("e1", "e2"))

        store.upsertEmailBody(body)
        store.upsertThread(thread)

        assertEquals(body, store.emailBody("e1"))
        assertEquals(thread, store.thread("t1"))
    }

    @Test
    fun `reports byte sizes and deletes individual cached bodies`() = runTest {
        store.upsertEmailBody(
            StoredEmailBody(
                emailId = "e1",
                payloadJson = "abc",
                sanitizedHtml = "é",
                plainText = null,
                cachedAtEpochMillis = 100,
                lastAccessedAtEpochMillis = 200,
            ),
        )

        assertEquals(
            listOf(StoredEmailBodyCacheEntry("e1", 5, 100, 200)),
            store.emailBodyCacheEntries(),
        )

        store.deleteEmailBody("e1")

        assertEquals(null, store.emailBody("e1"))
    }

    @Test
    fun `persists durable outbox operations in creation order`() = runTest {
        val later =
            StoredOutboxOperation(
                id = "op-2",
                emailId = "e2",
                kind = StoredOutboxKind.MAILBOXES,
                values = setOf("archive"),
                createdAtEpochMillis = 200,
            )
        val earlier =
            StoredOutboxOperation(
                id = "op-1",
                emailId = "e1",
                kind = StoredOutboxKind.KEYWORDS,
                values = setOf("\$seen"),
                createdAtEpochMillis = 100,
            )

        store.replaceOutboxOperations(listOf(later, earlier))

        assertEquals(listOf(earlier, later), store.outboxOperations())
        assertEquals(2, store.observeOutboxCount().first())
    }

    @Test
    fun `kill app mid compose restores the complete autosaved draft`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "compose-recovery-test"
        context.deleteDatabase(databaseName)
        val draft =
            StoredDraft(
                id = "draft-1",
                composeMode = StoredComposeMode.REPLY_ALL,
                bodyFormat = StoredBodyFormat.RICH_TEXT,
                identityId = "identity-1",
                from = StoredAddress("Alice", "alice@example.com"),
                to = listOf(StoredAddress("Bob", "bob@example.com")),
                cc = listOf(StoredAddress(null, "carol@example.com")),
                bcc = emptyList(),
                subject = "Re: Project",
                htmlBody = "<p>Draft body</p>",
                textBody = "Draft body",
                attachments =
                    listOf(
                        StoredDraftAttachment(
                            id = "attachment-1",
                            contentUri = "content://documents/report",
                            blobId = null,
                            type = "application/pdf",
                            name = "report.pdf",
                            size = 2048,
                            disposition = "attachment",
                            contentId = null,
                        ),
                    ),
                inReplyTo = "<message-1@example.com>",
                references = "<older@example.com> <message-1@example.com>",
                createdAtEpochMillis = 100,
                updatedAtEpochMillis = 200,
                pendingSendAtEpochMillis = 500,
            )

        RoomAccountMailStore(MailDatabase.open(context, databaseName)).use { firstProcess ->
            firstProcess.upsertDraft(draft)
        }

        RoomAccountMailStore(MailDatabase.open(context, databaseName)).use { restoredProcess ->
            assertEquals(draft, restoredProcess.draft("draft-1"))
        }
        context.deleteDatabase(databaseName)
    }

    @Test
    fun `stores identities and templates for offline compose`() = runTest {
        val identity =
            StoredIdentity(
                id = "identity-1",
                name = "Alice",
                email = "alice@example.com",
                replyTo = listOf(StoredAddress("Replies", "reply@example.com")),
                bcc = emptyList(),
                textSignature = "-- Alice",
                htmlSignature = "<p>— Alice</p>",
                mayDelete = true,
            )
        val template =
            StoredEmailTemplate(
                id = "template-1",
                name = "Status",
                subject = "Weekly status",
                body = "<p>All green.</p>",
                category = "Work",
                isFavorite = true,
                createdAtEpochMillis = 100,
                updatedAtEpochMillis = 200,
            )

        store.replaceIdentities(listOf(identity))
        store.upsertEmailTemplate(template)

        assertEquals(listOf(identity), store.observeIdentities().first())
        assertEquals(listOf(template), store.observeEmailTemplates().first())
    }

    @Test
    fun `notification dedupe atomically records each email once`() = runTest {
        assertEquals(true, store.markEmailNotified("email-1", 100))
        assertEquals(false, store.markEmailNotified("email-1", 200))
        assertEquals(true, store.markEmailNotified("email-2", 300))

        store.pruneNotifiedEmails(beforeEpochMillis = 250)

        assertEquals(true, store.markEmailNotified("email-1", 400))
        assertEquals(false, store.markEmailNotified("email-2", 500))
    }

    @Test
    fun `calendar snapshots retain JMAP account ownership and normalized payloads`() = runTest {
        val own =
            StoredCalendar(
                accountId = "acc-1",
                id = "default",
                name = "Personal",
                color = "#3b82f6",
                isDefault = true,
            )
        val shared =
            StoredCalendar(
                accountId = "acc-shared",
                id = "default",
                name = "Team",
                color = "#ef4444",
            )
        store.replaceCalendars("acc-1", listOf(own))
        store.replaceCalendars("acc-shared", listOf(shared))
        store.replaceCalendarEvents(
            accountId = "acc-1",
            events =
                listOf(
                    StoredCalendarEvent(
                        accountId = "acc-1",
                        id = "event-1",
                        calendarIds = setOf("default"),
                        title = "Every week",
                        start = "2026-07-23T10:00:00",
                        payloadJson =
                            """
                            {
                              "id": "event-1",
                              "recurrenceRules": [{"frequency": "weekly"}]
                            }
                            """.trimIndent(),
                    ),
                ),
        )

        assertEquals(
            listOf("acc-1:default", "acc-shared:default"),
            store.observeCalendars().first().map { "${it.accountId}:${it.id}" },
        )
        val event = store.observeCalendarEvents().first().single()
        assertEquals("acc-1", event.accountId)
        assertEquals(setOf("default"), event.calendarIds)
        assertEquals(true, "recurrenceRules" in event.payloadJson)
    }

    @Test
    fun `replacing one calendar account leaves shared account cache intact`() = runTest {
        store.replaceCalendars(
            "acc-1",
            listOf(StoredCalendar("acc-1", "cal-1", "Old")),
        )
        store.replaceCalendars(
            "acc-shared",
            listOf(StoredCalendar("acc-shared", "cal-shared", "Shared")),
        )
        store.replaceCalendars(
            "acc-1",
            listOf(StoredCalendar("acc-1", "cal-2", "New")),
        )

        assertEquals(
            listOf("cal-2", "cal-shared"),
            store.observeCalendars().first().map(StoredCalendar::id),
        )
    }

    @Test
    fun `contact card snapshots retain account ownership and birthday payloads`() = runTest {
        val own =
            StoredContactCard(
                accountId = "acc-1",
                id = "contact-1",
                addressBookIds = setOf("book-1"),
                displayName = "Ada Lovelace",
                sortName = "Lovelace Ada",
                payloadJson =
                    """
                    {
                      "id":"contact-1",
                      "name":{"full":"Ada Lovelace"},
                      "anniversaries":{
                        "birth":{"kind":"birth","date":"1815-12-10"}
                      }
                    }
                    """.trimIndent(),
            )
        val shared =
            own.copy(
                accountId = "acc-shared",
                id = "contact-shared",
                displayName = "Grace Hopper",
                sortName = "Hopper Grace",
            )

        store.replaceContactCards("acc-1", listOf(own))
        store.replaceContactCards("acc-shared", listOf(shared))

        assertEquals(
            listOf("acc-shared:contact-shared", "acc-1:contact-1"),
            store.observeContactCards().first().map { "${it.accountId}:${it.id}" },
        )
        assertEquals(
            true,
            "anniversaries" in store.observeContactCards().first().last().payloadJson,
        )
    }

    @Test
    fun `optimistic mailbox replacement removes stale query membership`() = runTest {
        store.replaceEmailPage(
            mailboxId = "inbox",
            position = 0,
            emails = listOf(email("e1")),
            queryState = "query-1",
            total = 1,
        )

        store.updateEmailKeywords("e1", setOf("\$seen", "\$flagged"))
        store.updateEmailMailboxes("e1", setOf("archive"))

        assertEquals(setOf("\$seen", "\$flagged"), store.email("e1")?.keywords)
        assertEquals(setOf("archive"), store.email("e1")?.mailboxIds)
        val inbox = store.observeEmailPage("inbox").first()
        assertEquals(emptyList<StoredEmail>(), inbox.emails)
        assertEquals(0, inbox.total)
    }

    @Test
    fun `destroy removes email body and query membership`() = runTest {
        val storedEmail = email("e1")
        store.replaceEmailPage("inbox", 0, listOf(storedEmail), "query-1", 1)
        store.upsertEmailBody(
            StoredEmailBody(
                emailId = "e1",
                payloadJson = """{"id":"e1"}""",
                sanitizedHtml = "<p>Body</p>",
                plainText = "Body",
                cachedAtEpochMillis = 100,
                lastAccessedAtEpochMillis = 100,
            ),
        )

        store.destroyEmail("e1")

        assertEquals(null, store.email("e1"))
        assertEquals(null, store.emailBody("e1"))
        assertEquals(emptyList<StoredEmail>(), store.observeEmailPage("inbox").first().emails)
    }

    @Test
    fun `mutation snapshot restores email body and exact query position`() = runTest {
        val body =
            StoredEmailBody(
                emailId = "e1",
                payloadJson = """{"id":"e1"}""",
                sanitizedHtml = "<p>Body</p>",
                plainText = "Body",
                cachedAtEpochMillis = 100,
                lastAccessedAtEpochMillis = 100,
            )
        store.replaceEmailPage(
            mailboxId = "inbox",
            position = 0,
            emails = listOf(email("e2"), email("e1"), email("e3")),
            queryState = "query-1",
            total = 3,
        )
        store.upsertEmailBody(body)
        val snapshot = requireNotNull(store.emailMutationSnapshot("e1"))

        store.destroyEmail("e1")
        store.restoreEmailMutation(snapshot)

        assertEquals(email("e1"), store.email("e1"))
        assertEquals(body, store.emailBody("e1"))
        val restored = store.observeEmailPage("inbox").first()
        assertEquals(listOf("e2", "e1", "e3"), restored.emails.map(StoredEmail::id))
        assertEquals("query-1", restored.queryState)
        assertEquals(3, restored.total)
    }

    @Test
    fun `database name is stable opaque and account-specific`() {
        val first = accountDatabaseName("person@example.com@mail.example.com")
        val repeated = accountDatabaseName("person@example.com@mail.example.com")
        val other = accountDatabaseName("other@example.com@mail.example.com")

        assertEquals(first, repeated)
        assertNotEquals(first, other)
        assertEquals("mail_", first.take("mail_".length))
        assertEquals(".db", first.takeLast(".db".length))
        assertEquals(false, first.contains("person"))
    }

    @Test
    fun `account stores stay isolated and deletion purges every cached row`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val factory = RoomAccountMailStoreFactory(context)
        val firstAccountId = "first-account"
        val secondAccountId = "second-account"
        context.deleteDatabase(accountDatabaseName(firstAccountId))
        context.deleteDatabase(accountDatabaseName(secondAccountId))

        try {
            factory.open(firstAccountId).use { firstStore ->
                firstStore.replaceMailboxes(listOf(mailbox("inbox", "First inbox", 1)))
                firstStore.replaceEmailPage(
                    "inbox",
                    0,
                    listOf(email("first-email")),
                    "first-query",
                    1,
                )
            }
            factory.open(secondAccountId).use { secondStore ->
                secondStore.replaceMailboxes(listOf(mailbox("inbox", "Second inbox", 1)))
                secondStore.replaceEmailPage(
                    "inbox",
                    0,
                    listOf(email("second-email")),
                    "second-query",
                    1,
                )
            }

            assertEquals(true, factory.delete(firstAccountId))

            factory.open(firstAccountId).use { deletedStore ->
                assertEquals(emptyList<StoredMailbox>(), deletedStore.observeMailboxes().first())
                assertEquals(
                    emptyList<StoredEmail>(),
                    deletedStore.observeEmailPage("inbox").first().emails,
                )
            }
            factory.open(secondAccountId).use { retainedStore ->
                assertEquals(
                    listOf("second-email"),
                    retainedStore.observeEmailPage("inbox").first().emails.map(StoredEmail::id),
                )
            }
        } finally {
            context.deleteDatabase(accountDatabaseName(firstAccountId))
            context.deleteDatabase(accountDatabaseName(secondAccountId))
        }
    }

    @Test
    fun `deleting an absent account store is idempotent`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val accountId = "absent-account"
        context.deleteDatabase(accountDatabaseName(accountId))

        assertEquals(true, RoomAccountMailStoreFactory(context).delete(accountId))
    }

    private fun mailbox(id: String, name: String, unread: Int): StoredMailbox = StoredMailbox(
        id = id,
        name = name,
        parentId = null,
        role = id,
        sortOrder = 0,
        totalEmails = 4,
        unreadEmails = unread,
        totalThreads = 4,
        unreadThreads = unread,
        mayReadItems = true,
        mayAddItems = true,
        mayRemoveItems = true,
        maySetSeen = true,
        maySetKeywords = true,
        mayCreateChild = true,
        mayRename = true,
        mayDelete = true,
        maySubmit = true,
        isSubscribed = true,
    )

    private fun email(id: String): StoredEmail = StoredEmail(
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
}
