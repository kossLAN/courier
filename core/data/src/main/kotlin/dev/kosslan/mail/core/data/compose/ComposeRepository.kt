package dev.kosslan.mail.core.data.compose

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.model.MailDraft
import dev.kosslan.mail.core.model.ScheduledMessage
import dev.kosslan.mail.core.model.SendReceipt
import kotlinx.coroutines.flow.Flow

/** Process-death-safe draft editing and outgoing submission operations. */
@Suppress("TooManyFunctions") // Cohesive draft lifecycle: edit, sync, send, schedule.
public interface ComposeRepository {
    /** Observes local drafts in most-recently-edited order. */
    public fun observeDrafts(): Flow<List<MailDraft>>

    /** Returns one local draft, or `null` when it no longer exists. */
    public suspend fun draft(id: String): MailDraft?

    /** Inserts or replaces one complete autosave snapshot. */
    public suspend fun saveDraft(draft: MailDraft): AppResult<Unit>

    /** Permanently removes one local draft. */
    public suspend fun deleteDraft(id: String): AppResult<Unit>

    /**
     * Uploads the draft into the server Drafts mailbox — replacing the server
     * copy it continues, if any — and drops the local copy on success, making
     * the server draft the single canonical version. Drafts owned by a pending
     * send are left untouched.
     */
    public suspend fun syncDraftToServer(draftId: String, draftMailboxId: String): AppResult<Unit>

    /** Uploads pending attachments, submits the message, and removes the draft on success. */
    public suspend fun sendDraft(
        draftId: String,
        sentMailboxId: String,
        holdForSeconds: Double? = null,
    ): AppResult<SendReceipt>

    /** Persists and schedules a WorkManager-backed undo-send window. */
    public suspend fun queueUndoSend(
        draftId: String,
        sentMailboxId: String,
        delaySeconds: Long,
    ): AppResult<Unit>

    /** Cancels an undo-send worker and restores its draft to editable state. */
    public suspend fun cancelUndoSend(draftId: String): AppResult<Unit>

    /** Sends a persisted draft after its WorkManager undo deadline. */
    public suspend fun sendPendingDraft(
        draftId: String,
        sentMailboxId: String,
    ): AppResult<SendReceipt>

    /** Lists pending server-side FUTURERELEASE submissions. */
    public suspend fun scheduledMessages(): AppResult<List<ScheduledMessage>>

    /** Cancels one pending server-side FUTURERELEASE submission. */
    public suspend fun cancelScheduled(submissionId: String): AppResult<Unit>
}
