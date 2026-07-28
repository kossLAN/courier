package dev.kosslan.mail.core.data.compose

import dev.kosslan.mail.core.jmap.BlobClient
import dev.kosslan.mail.core.jmap.EmailAddressDto
import dev.kosslan.mail.core.jmap.OutgoingAttachment
import dev.kosslan.mail.core.jmap.OutgoingEmail
import dev.kosslan.mail.core.jmap.ProtocolException
import dev.kosslan.mail.core.jmap.SubmissionApi
import dev.kosslan.mail.core.model.EmailAddress
import dev.kosslan.mail.core.model.MailDraft
import dev.kosslan.mail.core.model.ScheduledMessage
import dev.kosslan.mail.core.model.SendReceipt
import java.time.Instant

internal data class UploadedBlob(val id: String, val type: String, val size: Long)

internal interface SubmissionRemoteDataSource {
    suspend fun upload(bytes: ByteArray, type: String): UploadedBlob

    suspend fun send(draft: MailDraft, sentMailboxId: String, holdForSeconds: Double?): SendReceipt

    suspend fun saveDraft(draft: MailDraft, draftMailboxId: String, replaceEmailId: String?): String

    suspend fun scheduled(): List<ScheduledMessage>

    suspend fun cancelScheduled(submissionId: String)
}

internal object UnavailableSubmissionRemoteDataSource : SubmissionRemoteDataSource {
    override suspend fun upload(bytes: ByteArray, type: String): UploadedBlob = unavailable()

    override suspend fun send(
        draft: MailDraft,
        sentMailboxId: String,
        holdForSeconds: Double?,
    ): SendReceipt = unavailable()

    override suspend fun saveDraft(
        draft: MailDraft,
        draftMailboxId: String,
        replaceEmailId: String?,
    ): String = unavailable()

    override suspend fun scheduled(): List<ScheduledMessage> = unavailable()

    override suspend fun cancelScheduled(submissionId: String): Unit = unavailable()

    private fun unavailable(): Nothing =
        throw ProtocolException("Submission data source is unavailable")
}

internal class JmapSubmissionRemoteDataSource(
    private val api: SubmissionApi,
    private val blobClient: BlobClient,
) : SubmissionRemoteDataSource {
    override suspend fun upload(bytes: ByteArray, type: String): UploadedBlob {
        val uploaded = blobClient.upload(bytes, type)
        return UploadedBlob(uploaded.blobId, uploaded.type, uploaded.size)
    }

    override suspend fun send(
        draft: MailDraft,
        sentMailboxId: String,
        holdForSeconds: Double?,
    ): SendReceipt {
        val result =
            api.sendEmail(
                email = draft.toOutgoingEmail(),
                identityId = requireNotNull(draft.identityId) { "A sending identity is required" },
                sentMailboxId = sentMailboxId,
                holdForSeconds = holdForSeconds,
            )
        return SendReceipt(
            scheduled = result.scheduled,
            sendAt = result.sendAt?.let(Instant::parse),
            emailId = result.emailId,
            submissionId = result.emailSubmissionId,
        )
    }

    override suspend fun saveDraft(
        draft: MailDraft,
        draftMailboxId: String,
        replaceEmailId: String?,
    ): String = api.saveDraft(
        email = draft.toOutgoingEmail(),
        draftMailboxId = draftMailboxId,
        replaceEmailId = replaceEmailId,
    )

    override suspend fun scheduled(): List<ScheduledMessage> =
        api.listScheduledEmails().map { scheduled ->
            ScheduledMessage(
                submissionId = scheduled.emailSubmissionId,
                emailId = scheduled.emailId,
                identityId = scheduled.identityId,
                threadId = scheduled.threadId,
                sendAt = Instant.parse(scheduled.sendAt),
                subject = scheduled.subject,
                to = scheduled.to.map(EmailAddressDto::toDomain),
                from = scheduled.from.map(EmailAddressDto::toDomain),
                preview = scheduled.preview,
            )
        }

    override suspend fun cancelScheduled(submissionId: String) {
        api.cancelScheduledSend(submissionId)
    }
}

private fun MailDraft.toOutgoingEmail(): OutgoingEmail = OutgoingEmail(
    from = listOfNotNull(from?.toDto()),
    to = to.map(EmailAddress::toDto),
    cc = cc.map(EmailAddress::toDto),
    bcc = bcc.map(EmailAddress::toDto),
    subject = subject,
    htmlBody = htmlBody,
    textBody = textBody,
    attachments =
        attachments.map { attachment ->
            OutgoingAttachment(
                blobId = requireNotNull(attachment.blobId) { "Attachment is not uploaded" },
                type = attachment.type,
                name = attachment.name,
                size = attachment.size,
                disposition = attachment.disposition,
                cid = attachment.contentId,
            )
        },
    inReplyTo = inReplyTo,
    references = references,
)

private fun EmailAddress.toDto(): EmailAddressDto = EmailAddressDto(name, email)

private fun EmailAddressDto.toDomain(): EmailAddress = EmailAddress(name, email)
