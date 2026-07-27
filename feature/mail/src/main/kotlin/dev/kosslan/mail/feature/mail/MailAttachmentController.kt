package dev.kosslan.mail.feature.mail

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.mail.AttachmentDocumentWriter
import dev.kosslan.mail.core.data.mail.DownloadedAttachment
import dev.kosslan.mail.core.data.mail.MailRepository
import dev.kosslan.mail.core.model.EmailAttachment
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.launch

internal class MailAttachmentController(
    private val writer: AttachmentDocumentWriter,
    private val scope: CoroutineScope,
    private val repository: () -> MailRepository?,
    private val effects: SendChannel<MailEffect>,
    private val onError: () -> Unit,
) {
    private var pendingAttachment: DownloadedAttachment? = null

    fun download(attachment: EmailAttachment) {
        val activeRepository = repository() ?: return
        scope.launch {
            when (val result = activeRepository.downloadAttachment(attachment)) {
                is AppResult.Success -> prepareDestination(result.value)
                is AppResult.Failure -> onError()
            }
        }
    }

    fun save(destinationUri: String?) {
        val attachment = pendingAttachment
        pendingAttachment = null
        if (destinationUri == null || attachment == null) {
            return
        }
        scope.launch {
            if (writer.write(destinationUri, attachment) is AppResult.Failure) {
                onError()
            }
        }
    }

    private suspend fun prepareDestination(attachment: DownloadedAttachment) {
        pendingAttachment = attachment
        effects.send(
            MailEffect.ChooseAttachmentDestination(
                name = attachment.name,
                type = attachment.type,
            ),
        )
    }
}
