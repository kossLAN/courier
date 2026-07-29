package dev.kosslan.mail.feature.mail

import dev.kosslan.mail.core.common.Clock
import dev.kosslan.mail.core.model.ComposeMode
import dev.kosslan.mail.core.model.ContactKey
import dev.kosslan.mail.core.model.ContactSuggestion
import dev.kosslan.mail.core.model.EmailAddress
import dev.kosslan.mail.core.model.EmailBody
import dev.kosslan.mail.core.model.EmailKey
import dev.kosslan.mail.core.model.EmailSummary
import dev.kosslan.mail.core.model.ScheduledMessage
import dev.kosslan.mail.core.model.ThreadKey
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ComposeViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var composeRepository: FakeComposeRepository
    private lateinit var sessionManager: FakeComposeSessionManager
    private lateinit var viewModel: ComposeViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        composeRepository = FakeComposeRepository()
        sessionManager = FakeComposeSessionManager(composeRepository)
        viewModel = ComposeViewModel(sessionManager, Clock { NOW })
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `new compose request replaces the previous editor in the same account`() =
        runTest(dispatcher) {
            viewModel.onAction(startRequest())
            advanceUntilIdle()
            val firstDraftId = checkNotNull(viewModel.state.value.draft).id
            viewModel.onAction(ComposeAction.SubjectChanged("Previous message"))

            viewModel.onAction(startRequest())
            assertNull(viewModel.state.value.draft)
            assertTrue(viewModel.state.value.isLoading)
            advanceUntilIdle()

            assertNotEquals(firstDraftId, viewModel.state.value.draft?.id)
            assertEquals("", viewModel.state.value.draft?.subject)
        }

    @Test
    fun `failed durable save stops send and keeps the draft editable`() = runTest(dispatcher) {
        viewModel.onAction(startRequest())
        advanceUntilIdle()
        viewModel.onAction(ComposeAction.ToChanged("bob@example.com"))
        composeRepository.failSaves = true

        viewModel.onAction(ComposeAction.SendRequested("<p>Updated body</p>"))
        advanceUntilIdle()

        assertEquals(0, composeRepository.queuedSendCount)
        assertEquals(ComposeError.STORAGE, viewModel.state.value.error)
        assertEquals("<p>Updated body</p>", viewModel.state.value.draft?.htmlBody)
    }

    @Test
    fun `bcc only message is a valid undo send`() = runTest(dispatcher) {
        viewModel.onAction(startRequest())
        advanceUntilIdle()
        viewModel.onAction(ComposeAction.BccChanged("secret@example.com"))

        viewModel.onAction(ComposeAction.SendRequested("<p>Body</p>"))
        advanceUntilIdle()

        assertEquals(1, composeRepository.queuedSendCount)
        assertEquals(null, viewModel.state.value.error)
    }

    @Test
    fun `contact suggestion populates the active recipient field`() = runTest(dispatcher) {
        val suggestion =
            ContactSuggestion(
                contact = ContactKey(ACCOUNT_ID, "contact-1"),
                displayName = "Ada Lovelace",
                email = "ada@example.com",
            )
        val contacts = FakeComposeContactRepository(listOf(suggestion))
        sessionManager = FakeComposeSessionManager(composeRepository, contacts)
        viewModel = ComposeViewModel(sessionManager, Clock { NOW })
        viewModel.onAction(startRequest())
        advanceUntilIdle()

        viewModel.onAction(ComposeAction.ToChanged("ad"))
        advanceUntilIdle()

        assertEquals("ad", contacts.lastAutocompleteQuery)
        assertEquals(listOf(suggestion), viewModel.state.value.recipientSuggestions)
        assertEquals(RecipientField.TO, viewModel.state.value.activeRecipientField)

        viewModel.onAction(
            ComposeAction.RecipientSuggestionSelected(RecipientField.TO, suggestion),
        )

        assertEquals("Ada Lovelace <ada@example.com>, ", viewModel.state.value.toText)
        assertEquals(
            listOf(EmailAddress("Ada Lovelace", "ada@example.com")),
            viewModel.state.value.draft?.to,
        )
        assertEquals(emptyList<ContactSuggestion>(), viewModel.state.value.recipientSuggestions)
    }

    @Test
    fun `draft email request seeds the editor from the saved server draft`() = runTest(dispatcher) {
        sessionManager.mail.bodies = mapOf("email-1" to serverDraftBody())

        viewModel.onAction(
            ComposeAction.Start(
                accountId = ACCOUNT_ID,
                request =
                    ComposeRequest(
                        mode = ComposeMode.DRAFT,
                        sourceEmailId = "email-1",
                    ),
                unknownSenderLabel = "Unknown sender",
            ),
        )
        advanceUntilIdle()

        val draft = checkNotNull(viewModel.state.value.draft)
        assertEquals("Project", draft.subject)
        assertEquals("bob@example.com", viewModel.state.value.toText)
        assertEquals("<p>Original</p>", draft.htmlBody)
        assertEquals("email-1", draft.sourceEmailId)
        assertNull(viewModel.state.value.error)
    }

    @Test
    fun `closing an untouched editor discards the local draft`() = runTest(dispatcher) {
        viewModel.onAction(startRequest())
        advanceUntilIdle()
        val draftId = checkNotNull(viewModel.state.value.draft).id

        viewModel.onAction(ComposeAction.EditorClosed)
        advanceUntilIdle()

        assertNull(composeRepository.draft(draftId))
        assertEquals(emptyList<Pair<String, String>>(), composeRepository.syncedDrafts)
    }

    @Test
    fun `closing an edited editor uploads the draft to the server drafts mailbox`() =
        runTest(dispatcher) {
            viewModel.onAction(startRequest())
            advanceUntilIdle()
            viewModel.onAction(ComposeAction.SubjectChanged("Keep me"))
            val draftId = checkNotNull(viewModel.state.value.draft).id

            viewModel.onAction(ComposeAction.EditorClosed)
            advanceUntilIdle()

            assertEquals(listOf(draftId to "drafts"), composeRepository.syncedDrafts)
        }

    private fun serverDraftBody(): EmailBody {
        val summary =
            EmailSummary(
                key = EmailKey(ACCOUNT_ID, "email-1"),
                threadKey = ThreadKey(ACCOUNT_ID, "thread-1"),
                mailboxIds = setOf("drafts"),
                keywords = setOf("\$draft"),
                size = 100,
                receivedAt = Instant.ofEpochMilli(NOW),
                sender = EmailAddress("Alice", "alice@example.com"),
                recipients = listOf("bob@example.com"),
                subject = "Project",
                preview = "Original",
                hasAttachment = false,
            )
        return EmailBody(
            summary = summary,
            sentAt = null,
            from = listOf(EmailAddress("Alice", "alice@example.com")),
            to = listOf(EmailAddress("Bob", "bob@example.com")),
            cc = emptyList(),
            bcc = emptyList(),
            replyTo = emptyList(),
            sanitizedHtml = "<p>Original</p>",
            plainText = "Original",
            attachments = emptyList(),
            rawBlobId = null,
        )
    }

    private fun startRequest(): ComposeAction.Start = ComposeAction.Start(
        accountId = ACCOUNT_ID,
        request = ComposeRequest(),
        unknownSenderLabel = "Unknown sender",
    )
}

@OptIn(ExperimentalCoroutinesApi::class)
class ScheduledViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `cancel removes a server scheduled submission after refresh`() = runTest(dispatcher) {
        val repository =
            FakeComposeRepository(
                scheduled =
                    listOf(
                        ScheduledMessage(
                            submissionId = "submission-1",
                            emailId = "email-1",
                            identityId = "identity-1",
                            threadId = null,
                            sendAt = Instant.parse("2026-07-24T16:00:00Z"),
                            subject = "Later",
                            to = listOf(EmailAddress(null, "bob@example.com")),
                            from = listOf(EmailAddress(null, "alice@example.com")),
                            preview = null,
                        ),
                    ),
            )
        val viewModel = ScheduledViewModel(FakeComposeSessionManager(repository))

        viewModel.onAction(ScheduledAction.Start(ACCOUNT_ID))
        advanceUntilIdle()
        viewModel.onAction(ScheduledAction.Cancel("submission-1"))
        advanceUntilIdle()

        assertEquals(emptyList<ScheduledMessage>(), viewModel.state.value.messages)
        assertEquals(listOf("submission-1"), repository.canceledSubmissions)
    }
}

internal const val ACCOUNT_ID: String = "account-1"
private const val NOW: Long = 1_700_000_000_000L
