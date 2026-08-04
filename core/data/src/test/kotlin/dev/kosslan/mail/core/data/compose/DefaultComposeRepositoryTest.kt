package dev.kosslan.mail.core.data.compose

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.common.Clock
import dev.kosslan.mail.core.data.mail.DownloadedAttachment
import dev.kosslan.mail.core.data.mail.MailMutationResult
import dev.kosslan.mail.core.data.mail.MailRepository
import dev.kosslan.mail.core.model.ComposeBodyFormat
import dev.kosslan.mail.core.model.DraftAttachment
import dev.kosslan.mail.core.model.EmailAddress
import dev.kosslan.mail.core.model.EmailAttachment
import dev.kosslan.mail.core.model.EmailBody
import dev.kosslan.mail.core.model.EmailKey
import dev.kosslan.mail.core.model.EmailPage
import dev.kosslan.mail.core.model.EmailThread
import dev.kosslan.mail.core.model.MailDraft
import dev.kosslan.mail.core.model.Mailbox
import dev.kosslan.mail.core.model.SendReceipt
import dev.kosslan.mail.core.model.ThreadKey
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class DefaultComposeRepositoryTest {
    @Test
    fun `send uploads local attachments then removes the durable draft`() = runTest {
        val storage = FakeDraftStorage(draft())
        val remote = FakeSubmissionRemote()
        val repository =
            DefaultComposeRepository(
                accountId = "account-1",
                storage = storage,
                remote = remote,
                attachmentReader = AttachmentContentReader { AppResult.Success(byteArrayOf(1, 2)) },
                sendWorkScheduler = FakeSendWorkScheduler(),
                clock = Clock { NOW },
            )

        val result = repository.sendDraft("draft-1", "sent")

        assertInstanceOf(AppResult.Success::class.java, result)
        assertEquals("blob-1", remote.sentDraft?.attachments?.single()?.blobId)
        assertNull(storage.draft("draft-1"))
    }

    @Test
    fun `failed send keeps the uploaded draft for process death retry`() = runTest {
        val storage = FakeDraftStorage(draft())
        val remote =
            FakeSubmissionRemote(
                sendError = dev.kosslan.mail.core.jmap.NetworkException("offline"),
            )
        val repository =
            DefaultComposeRepository(
                accountId = "account-1",
                storage = storage,
                remote = remote,
                attachmentReader = AttachmentContentReader { AppResult.Success(byteArrayOf(1, 2)) },
                sendWorkScheduler = FakeSendWorkScheduler(),
                clock = Clock { NOW },
            )

        val result = repository.sendDraft("draft-1", "sent")

        assertEquals(AppError.Network("offline"), (result as AppResult.Failure).error)
        assertEquals("blob-1", storage.draft("draft-1")?.attachments?.single()?.blobId)
    }

    @Test
    fun `send destroys the origin server draft once the message is out`() = runTest {
        val storage =
            FakeDraftStorage(draft(attachment = null).copy(sourceEmailId = "email-9"))
        val originMail = RecordingMailRepository()
        val repository =
            DefaultComposeRepository(
                accountId = "account-1",
                storage = storage,
                remote = FakeSubmissionRemote(),
                attachmentReader = AttachmentContentReader { AppResult.Success(byteArrayOf(1)) },
                sendWorkScheduler = FakeSendWorkScheduler(),
                clock = Clock { NOW },
                originMail = originMail,
            )

        val result = repository.sendDraft("draft-1", "sent")

        assertInstanceOf(AppResult.Success::class.java, result)
        assertEquals(listOf(EmailKey("account-1", "email-9")), originMail.destroyed)
    }

    @Test
    fun `failed send keeps the origin server draft`() = runTest {
        val storage =
            FakeDraftStorage(draft(attachment = null).copy(sourceEmailId = "email-9"))
        val originMail = RecordingMailRepository()
        val repository =
            DefaultComposeRepository(
                accountId = "account-1",
                storage = storage,
                remote =
                    FakeSubmissionRemote(
                        sendError = dev.kosslan.mail.core.jmap.NetworkException("offline"),
                    ),
                attachmentReader = AttachmentContentReader { AppResult.Success(byteArrayOf(1)) },
                sendWorkScheduler = FakeSendWorkScheduler(),
                clock = Clock { NOW },
                originMail = originMail,
            )

        repository.sendDraft("draft-1", "sent")

        assertEquals(emptyList<EmailKey>(), originMail.destroyed)
    }

    @Test
    fun `sync to server replaces the origin draft and drops the local copy`() = runTest {
        val storage =
            FakeDraftStorage(draft(attachment = null).copy(sourceEmailId = "email-9"))
        val remote = FakeSubmissionRemote()
        val repository =
            DefaultComposeRepository(
                accountId = "account-1",
                storage = storage,
                remote = remote,
                attachmentReader = AttachmentContentReader { AppResult.Success(byteArrayOf(1)) },
                sendWorkScheduler = FakeSendWorkScheduler(),
                clock = Clock { NOW },
            )

        val result = repository.syncDraftToServer("draft-1", "drafts")

        assertInstanceOf(AppResult.Success::class.java, result)
        assertEquals("Subject", remote.savedDraft?.subject)
        assertEquals("email-9", remote.savedReplaceEmailId)
        assertNull(storage.draft("draft-1"))
    }

    @Test
    fun `failed server sync keeps the durable local draft`() = runTest {
        val storage = FakeDraftStorage(draft(attachment = null))
        val remote =
            FakeSubmissionRemote(
                sendError = dev.kosslan.mail.core.jmap.NetworkException("offline"),
            )
        val repository =
            DefaultComposeRepository(
                accountId = "account-1",
                storage = storage,
                remote = remote,
                attachmentReader = AttachmentContentReader { AppResult.Success(byteArrayOf(1)) },
                sendWorkScheduler = FakeSendWorkScheduler(),
                clock = Clock { NOW },
            )

        val result = repository.syncDraftToServer("draft-1", "drafts")

        assertInstanceOf(AppResult.Failure::class.java, result)
        assertEquals("draft-1", storage.draft("draft-1")?.id)
    }

    @Test
    fun `server sync leaves a draft owned by a pending send alone`() = runTest {
        val storage =
            FakeDraftStorage(
                draft(attachment = null).copy(pendingSendAt = Instant.ofEpochMilli(NOW)),
            )
        val remote = FakeSubmissionRemote()
        val repository =
            DefaultComposeRepository(
                accountId = "account-1",
                storage = storage,
                remote = remote,
                attachmentReader = AttachmentContentReader { AppResult.Success(byteArrayOf(1)) },
                sendWorkScheduler = FakeSendWorkScheduler(),
                clock = Clock { NOW },
            )

        val result = repository.syncDraftToServer("draft-1", "drafts")

        assertInstanceOf(AppResult.Success::class.java, result)
        assertNull(remote.savedDraft)
        assertEquals("draft-1", storage.draft("draft-1")?.id)
    }

    @Test
    fun `undo send persists its deadline before scheduling worker`() = runTest {
        val storage = FakeDraftStorage(draft(attachment = null))
        val scheduler = FakeSendWorkScheduler()
        val repository =
            DefaultComposeRepository(
                accountId = "account-1",
                storage = storage,
                remote = FakeSubmissionRemote(),
                attachmentReader = AttachmentContentReader {
                    AppResult.Failure(AppError.Storage())
                },
                sendWorkScheduler = scheduler,
                clock = Clock { NOW },
            )

        repository.queueUndoSend("draft-1", "sent", delaySeconds = 10)

        assertEquals(Instant.ofEpochMilli(NOW + 10_000), storage.draft("draft-1")?.pendingSendAt)
        assertEquals(ScheduledWork("account-1", "draft-1", "sent", 10), scheduler.scheduled)

        repository.cancelUndoSend("draft-1")

        assertNull(storage.draft("draft-1")?.pendingSendAt)
        assertEquals("draft-1", scheduler.canceledDraftId)
    }

    private fun draft(attachment: DraftAttachment? = localAttachment()): MailDraft = MailDraft(
        id = "draft-1",
        bodyFormat = ComposeBodyFormat.RICH_TEXT,
        identityId = "identity-1",
        from = EmailAddress("Alice", "alice@example.com"),
        to = listOf(EmailAddress("Bob", "bob@example.com")),
        subject = "Subject",
        htmlBody = "<p>Body</p>",
        textBody = "Body",
        attachments = listOfNotNull(attachment),
        createdAt = Instant.ofEpochMilli(NOW),
        updatedAt = Instant.ofEpochMilli(NOW),
    )

    private fun localAttachment(): DraftAttachment = DraftAttachment(
        id = "attachment-1",
        contentUri = "content://document/report",
        blobId = null,
        type = "application/pdf",
        name = "report.pdf",
        size = 2,
    )
}

private class FakeDraftStorage(initial: MailDraft?) : DraftStorage {
    private val drafts = MutableStateFlow(listOfNotNull(initial))

    override fun observeDrafts(): Flow<List<MailDraft>> = drafts

    override suspend fun draft(id: String): MailDraft? = drafts.value.firstOrNull { it.id == id }

    override suspend fun save(draft: MailDraft) {
        drafts.value = drafts.value.filterNot { it.id == draft.id } + draft
    }

    override suspend fun delete(id: String) {
        drafts.value = drafts.value.filterNot { it.id == id }
    }
}

private class FakeSubmissionRemote(
    private val sendError: dev.kosslan.mail.core.jmap.JmapException? = null,
) : SubmissionRemoteDataSource {
    var sentDraft: MailDraft? = null
    var savedDraft: MailDraft? = null
    var savedReplaceEmailId: String? = null

    override suspend fun upload(bytes: ByteArray, type: String): UploadedBlob =
        UploadedBlob("blob-1", type, bytes.size.toLong())

    override suspend fun send(
        draft: MailDraft,
        sentMailboxId: String,
        holdForSeconds: Double?,
    ): SendReceipt {
        sendError?.let { throw it }
        sentDraft = draft
        return SendReceipt(false, null, "email-1", "submission-1")
    }

    override suspend fun saveDraft(
        draft: MailDraft,
        draftMailboxId: String,
        replaceEmailId: String?,
    ): String {
        sendError?.let { throw it }
        savedDraft = draft
        savedReplaceEmailId = replaceEmailId
        return "server-draft-1"
    }

    override suspend fun scheduled() = emptyList<dev.kosslan.mail.core.model.ScheduledMessage>()

    override suspend fun cancelScheduled(submissionId: String) = Unit
}

private data class ScheduledWork(
    val accountId: String,
    val draftId: String,
    val sentMailboxId: String,
    val delaySeconds: Long,
)

private class RecordingMailRepository : MailRepository {
    val destroyed = mutableListOf<EmailKey>()

    override suspend fun destroyEmail(email: EmailKey): AppResult<MailMutationResult> {
        destroyed += email
        return AppResult.Success(MailMutationResult(queued = false))
    }

    override fun observeMailboxes(): Flow<List<Mailbox>> = error("Not used")

    override suspend fun refreshMailboxes(): AppResult<Unit> = error("Not used")

    override fun observeEmails(mailboxId: String): Flow<EmailPage> = error("Not used")

    override suspend fun refreshEmails(
        mailboxId: String,
        position: Int,
        limit: Int,
    ): AppResult<Unit> = error("Not used")

    override fun observePendingMutationCount(): Flow<Int> = error("Not used")

    override fun observeIsOnline(): Flow<Boolean> = error("Not used")

    override suspend fun setSeen(email: EmailKey, seen: Boolean): AppResult<MailMutationResult> =
        error("Not used")

    override suspend fun setFlagged(
        email: EmailKey,
        flagged: Boolean,
    ): AppResult<MailMutationResult> = error("Not used")

    override suspend fun moveEmail(
        email: EmailKey,
        targetMailboxIds: Set<String>,
    ): AppResult<MailMutationResult> = error("Not used")

    override suspend fun moveToJunk(email: EmailKey): AppResult<MailMutationResult> =
        error("Not used")

    override suspend fun undoLastMove(): AppResult<MailMutationResult> = error("Not used")

    override suspend fun flushPendingMutations(): AppResult<Unit> = error("Not used")

    override suspend fun emailBody(email: EmailKey): AppResult<EmailBody> = error("Not used")

    override suspend fun thread(thread: ThreadKey): AppResult<EmailThread> = error("Not used")

    override suspend fun downloadAttachment(
        attachment: EmailAttachment,
    ): AppResult<DownloadedAttachment> = error("Not used")
}

private class FakeSendWorkScheduler : SendWorkScheduler {
    var scheduled: ScheduledWork? = null
    var canceledDraftId: String? = null

    override fun schedule(
        accountId: String,
        draftId: String,
        sentMailboxId: String,
        delaySeconds: Long,
    ) {
        scheduled = ScheduledWork(accountId, draftId, sentMailboxId, delaySeconds)
    }

    override fun cancel(draftId: String) {
        canceledDraftId = draftId
    }
}

private const val NOW = 1_700_000_000_000L
