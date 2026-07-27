package dev.kosslan.mail.core.data.compose

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.common.Clock
import dev.kosslan.mail.core.data.mail.mailResult
import dev.kosslan.mail.core.model.DraftAttachment
import dev.kosslan.mail.core.model.MailDraft
import java.time.Instant

internal class DraftAttachmentUploader(
    private val storage: DraftStorage,
    private val remote: SubmissionRemoteDataSource,
    private val attachmentReader: AttachmentContentReader,
    private val clock: Clock,
) {
    suspend fun upload(draft: MailDraft): AppResult<MailDraft> {
        var current = draft
        draft.attachments.forEachIndexed { index, attachment ->
            if (attachment.blobId == null) {
                when (val uploaded = uploadOne(attachment)) {
                    is AppResult.Failure -> return uploaded

                    is AppResult.Success -> {
                        current = current.withUploadedAttachment(index, attachment, uploaded.value)
                        storage.save(current)
                    }
                }
            }
        }
        return AppResult.Success(current)
    }

    private suspend fun uploadOne(attachment: DraftAttachment): AppResult<UploadedBlob> {
        val uri =
            attachment.contentUri
                ?: return AppResult.Failure(
                    AppError.Storage("Attachment content is unavailable"),
                )
        return when (val bytes = attachmentReader.read(uri)) {
            is AppResult.Failure -> bytes
            is AppResult.Success -> mailResult { remote.upload(bytes.value, attachment.type) }
        }
    }

    private fun MailDraft.withUploadedAttachment(
        index: Int,
        attachment: DraftAttachment,
        blob: UploadedBlob,
    ): MailDraft {
        val updated = attachments.toMutableList()
        updated[index] = attachment.copy(blobId = blob.id, type = blob.type, size = blob.size)
        return copy(
            attachments = updated,
            updatedAt = Instant.ofEpochMilli(clock.nowEpochMillis()),
        )
    }
}
