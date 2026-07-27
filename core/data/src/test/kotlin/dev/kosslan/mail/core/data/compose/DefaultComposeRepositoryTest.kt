package dev.kosslan.mail.core.data.compose

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.common.Clock
import dev.kosslan.mail.core.model.ComposeBodyFormat
import dev.kosslan.mail.core.model.DraftAttachment
import dev.kosslan.mail.core.model.EmailAddress
import dev.kosslan.mail.core.model.MailDraft
import dev.kosslan.mail.core.model.SendReceipt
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

    override suspend fun scheduled() = emptyList<dev.kosslan.mail.core.model.ScheduledMessage>()

    override suspend fun cancelScheduled(submissionId: String) = Unit
}

private data class ScheduledWork(
    val accountId: String,
    val draftId: String,
    val sentMailboxId: String,
    val delaySeconds: Long,
)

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
