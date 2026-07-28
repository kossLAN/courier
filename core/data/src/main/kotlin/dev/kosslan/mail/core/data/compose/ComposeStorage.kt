package dev.kosslan.mail.core.data.compose

import dev.kosslan.mail.core.database.AccountMailStore
import dev.kosslan.mail.core.database.StoredAddress
import dev.kosslan.mail.core.database.StoredBodyFormat
import dev.kosslan.mail.core.database.StoredComposeMode
import dev.kosslan.mail.core.database.StoredDraft
import dev.kosslan.mail.core.database.StoredDraftAttachment
import dev.kosslan.mail.core.model.ComposeBodyFormat
import dev.kosslan.mail.core.model.ComposeMode
import dev.kosslan.mail.core.model.DraftAttachment
import dev.kosslan.mail.core.model.EmailAddress
import dev.kosslan.mail.core.model.MailDraft
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal interface DraftStorage {
    fun observeDrafts(): Flow<List<MailDraft>>

    suspend fun draft(id: String): MailDraft?

    suspend fun save(draft: MailDraft)

    suspend fun delete(id: String)
}

internal class DatabaseDraftStorage(private val store: AccountMailStore) : DraftStorage {
    override fun observeDrafts(): Flow<List<MailDraft>> =
        store.observeDrafts().map { drafts -> drafts.map(StoredDraft::toDomain) }

    override suspend fun draft(id: String): MailDraft? = store.draft(id)?.toDomain()

    override suspend fun save(draft: MailDraft) {
        store.upsertDraft(draft.toStored())
    }

    override suspend fun delete(id: String) {
        store.deleteDraft(id)
    }
}

private fun MailDraft.toStored(): StoredDraft = StoredDraft(
    id = id,
    composeMode = StoredComposeMode.valueOf(mode.name),
    bodyFormat = StoredBodyFormat.valueOf(bodyFormat.name),
    identityId = identityId,
    from = from?.toStored(),
    to = to.map(EmailAddress::toStored),
    cc = cc.map(EmailAddress::toStored),
    bcc = bcc.map(EmailAddress::toStored),
    subject = subject,
    htmlBody = htmlBody,
    textBody = textBody,
    attachments = attachments.map(DraftAttachment::toStored),
    inReplyTo = inReplyTo,
    references = references,
    sourceEmailId = sourceEmailId,
    createdAtEpochMillis = createdAt.toEpochMilli(),
    updatedAtEpochMillis = updatedAt.toEpochMilli(),
    pendingSendAtEpochMillis = pendingSendAt?.toEpochMilli(),
)

private fun StoredDraft.toDomain(): MailDraft = MailDraft(
    id = id,
    mode = ComposeMode.valueOf(composeMode.name),
    bodyFormat = ComposeBodyFormat.valueOf(bodyFormat.name),
    identityId = identityId,
    from = from?.toDomain(),
    to = to.map(StoredAddress::toDomain),
    cc = cc.map(StoredAddress::toDomain),
    bcc = bcc.map(StoredAddress::toDomain),
    subject = subject,
    htmlBody = htmlBody,
    textBody = textBody,
    attachments = attachments.map(StoredDraftAttachment::toDomain),
    inReplyTo = inReplyTo,
    references = references,
    sourceEmailId = sourceEmailId,
    createdAt = Instant.ofEpochMilli(createdAtEpochMillis),
    updatedAt = Instant.ofEpochMilli(updatedAtEpochMillis),
    pendingSendAt = pendingSendAtEpochMillis?.let(Instant::ofEpochMilli),
)

private fun EmailAddress.toStored(): StoredAddress = StoredAddress(name, email)

private fun StoredAddress.toDomain(): EmailAddress = EmailAddress(name, email)

private fun DraftAttachment.toStored(): StoredDraftAttachment = StoredDraftAttachment(
    id = id,
    contentUri = contentUri,
    blobId = blobId,
    type = type,
    name = name,
    size = size,
    disposition = disposition,
    contentId = contentId,
)

private fun StoredDraftAttachment.toDomain(): DraftAttachment = DraftAttachment(
    id = id,
    contentUri = contentUri,
    blobId = blobId,
    type = type,
    name = name,
    size = size,
    disposition = disposition,
    contentId = contentId,
)
