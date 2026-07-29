package dev.kosslan.mail.core.data.compose

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.common.Clock
import dev.kosslan.mail.core.data.mail.MailRepository
import dev.kosslan.mail.core.data.mail.mailResult
import dev.kosslan.mail.core.model.EmailKey
import dev.kosslan.mail.core.model.MailDraft
import dev.kosslan.mail.core.model.ScheduledMessage
import dev.kosslan.mail.core.model.SendReceipt
import dev.kosslan.mail.lib.emailhtml.htmlToPlainText
import dev.kosslan.mail.lib.emailhtml.rewriteInlineImages
import java.time.Instant
import kotlinx.coroutines.flow.Flow

@Suppress("TooManyFunctions") // Cohesive draft lifecycle: edit, sync, send, schedule.
internal class DefaultComposeRepository(
    private val accountId: String,
    private val storage: DraftStorage,
    private val remote: SubmissionRemoteDataSource,
    private val attachmentReader: AttachmentContentReader,
    private val sendWorkScheduler: SendWorkScheduler,
    private val clock: Clock,
    private val originMail: MailRepository? = null,
) : ComposeRepository {
    private val attachmentUploader =
        DraftAttachmentUploader(storage, remote, attachmentReader, clock)

    override fun observeDrafts(): Flow<List<MailDraft>> = storage.observeDrafts()

    override suspend fun draft(id: String): MailDraft? = storage.draft(id)

    override suspend fun saveDraft(draft: MailDraft): AppResult<Unit> =
        localStorageResult { storage.save(draft) }

    override suspend fun deleteDraft(id: String): AppResult<Unit> =
        localStorageResult { storage.delete(id) }

    override suspend fun syncDraftToServer(
        draftId: String,
        draftMailboxId: String,
    ): AppResult<Unit> {
        val existing = storage.draft(draftId)
        // A missing draft was already consumed; a queued or scheduled send
        // owns its draft's lifecycle.
        if (existing == null || existing.pendingSendAt != null) {
            return AppResult.Success(Unit)
        }
        return when (val prepared = attachmentUploader.upload(existing)) {
            is AppResult.Failure -> prepared

            is AppResult.Success ->
                mailResult {
                    remote.saveDraft(
                        draft = prepared.value.prepareInlineImages(),
                        draftMailboxId = draftMailboxId,
                        replaceEmailId = existing.sourceEmailId,
                    )
                    storage.delete(draftId)
                }
        }
    }

    override suspend fun sendDraft(
        draftId: String,
        sentMailboxId: String,
        holdForSeconds: Double?,
    ): AppResult<SendReceipt> {
        val existing = storage.draft(draftId)
        return if (existing == null) {
            AppResult.Failure(AppError.Storage("Draft no longer exists"))
        } else {
            when (val prepared = attachmentUploader.upload(existing)) {
                is AppResult.Failure -> prepared

                is AppResult.Success ->
                    remote.sendAndDelete(
                        storage = storage,
                        draft = prepared.value,
                        sentMailboxId = sentMailboxId,
                        holdForSeconds = holdForSeconds,
                        originMail = originMail,
                        localAccountId = accountId,
                    )
            }
        }
    }

    override suspend fun queueUndoSend(
        draftId: String,
        sentMailboxId: String,
        delaySeconds: Long,
    ): AppResult<Unit> {
        val draft = storage.draft(draftId)
        return when {
            draft == null -> AppResult.Failure(AppError.Storage("Draft no longer exists"))

            delaySeconds <= 0 ->
                AppResult.Failure(AppError.Protocol("Undo-send delay must be positive"))

            else -> {
                val deadline =
                    Instant.ofEpochMilli(
                        clock.nowEpochMillis() + delaySeconds * MILLIS_PER_SECOND,
                    )
                storage.save(draft.copy(pendingSendAt = deadline))
                sendWorkScheduler.schedule(accountId, draftId, sentMailboxId, delaySeconds)
                AppResult.Success(Unit)
            }
        }
    }

    override suspend fun cancelUndoSend(draftId: String): AppResult<Unit> {
        sendWorkScheduler.cancel(draftId)
        val draft = storage.draft(draftId) ?: return AppResult.Success(Unit)
        storage.save(draft.copy(pendingSendAt = null))
        return AppResult.Success(Unit)
    }

    override suspend fun sendPendingDraft(
        draftId: String,
        sentMailboxId: String,
    ): AppResult<SendReceipt> = sendDraft(draftId, sentMailboxId)

    override suspend fun scheduledMessages(): AppResult<List<ScheduledMessage>> =
        mailResult(remote::scheduled)

    override suspend fun cancelScheduled(submissionId: String): AppResult<Unit> =
        mailResult { remote.cancelScheduled(submissionId) }
}

internal fun interface SendWorkScheduler {
    fun schedule(accountId: String, draftId: String, sentMailboxId: String, delaySeconds: Long)

    fun cancel(draftId: String) = Unit
}

private suspend fun localStorageResult(block: suspend () -> Unit): AppResult<Unit> = try {
    block()
    AppResult.Success(Unit)
} catch (error: IllegalStateException) {
    AppResult.Failure(AppError.Storage(error.message))
}

private suspend fun SubmissionRemoteDataSource.sendAndDelete(
    storage: DraftStorage,
    draft: MailDraft,
    sentMailboxId: String,
    holdForSeconds: Double?,
    originMail: MailRepository?,
    localAccountId: String,
): AppResult<SendReceipt> {
    val result =
        mailResult {
            send(draft.prepareInlineImages(), sentMailboxId, holdForSeconds)
        }
    if (result is AppResult.Success) {
        storage.delete(draft.id)
        // The message is already out, so the send must not fail over cleanup;
        // the origin server draft is destroyed through the durable outbox and
        // a rejected destroy only leaves a stale draft behind.
        draft.sourceEmailId?.let { originMail?.destroyEmail(EmailKey(localAccountId, it)) }
    }
    return result
}

private fun MailDraft.prepareInlineImages(): MailDraft {
    val html = htmlBody ?: return this
    val rewrite = rewriteInlineImages(html)
    val usedContentIds = rewrite.usedCids.toSet()
    return copy(
        htmlBody = rewrite.html,
        textBody = htmlToPlainText(rewrite.html),
        attachments =
            attachments.filter { attachment ->
                attachment.disposition != "inline" ||
                    attachment.contentId == null ||
                    attachment.contentId in usedContentIds
            },
    )
}

private const val MILLIS_PER_SECOND = 1_000L
