package dev.kosslan.mail.core.data.outbox

import dev.kosslan.mail.core.data.mail.MailRemoteDataSource
import dev.kosslan.mail.core.data.mail.mailResult
import dev.kosslan.mail.core.database.AccountMailStore
import dev.kosslan.mail.core.database.StoredOutboxKind
import dev.kosslan.mail.core.database.StoredOutboxOperation

internal class DatabaseOutboxStorage(private val store: AccountMailStore) : OutboxStorage {
    override suspend fun read(): List<OutboxEntry> =
        store.outboxOperations().map(StoredOutboxOperation::toEntry)

    override suspend fun replace(entries: List<OutboxEntry>) {
        store.replaceOutboxOperations(entries.map(OutboxEntry::toStored))
    }
}

internal class RemoteMutationExecutor(private val remote: MailRemoteDataSource) : MutationRemote {
    override suspend fun apply(operation: EmailMutation) = mailResult {
        when (operation) {
            is EmailMutation.Keywords ->
                remote.setKeywords(operation.emailId, operation.keywords)

            is EmailMutation.Mailboxes ->
                remote.setMailboxes(operation.emailId, operation.mailboxIds)

            is EmailMutation.Destroy ->
                remote.destroyEmail(operation.emailId)
        }
    }
}

private fun StoredOutboxOperation.toEntry(): OutboxEntry = OutboxEntry(
    id = id,
    operation =
        when (kind) {
            StoredOutboxKind.KEYWORDS -> EmailMutation.Keywords(emailId, values)
            StoredOutboxKind.MAILBOXES -> EmailMutation.Mailboxes(emailId, values)
            StoredOutboxKind.DESTROY -> EmailMutation.Destroy(emailId)
        },
    createdAtEpochMillis = createdAtEpochMillis,
    attempts = attempts,
    lastError = lastError,
)

private fun OutboxEntry.toStored(): StoredOutboxOperation = StoredOutboxOperation(
    id = id,
    emailId = operation.emailId,
    kind =
        when (operation) {
            is EmailMutation.Keywords -> StoredOutboxKind.KEYWORDS
            is EmailMutation.Mailboxes -> StoredOutboxKind.MAILBOXES
            is EmailMutation.Destroy -> StoredOutboxKind.DESTROY
        },
    values =
        when (val value = operation) {
            is EmailMutation.Keywords -> value.keywords
            is EmailMutation.Mailboxes -> value.mailboxIds
            is EmailMutation.Destroy -> emptySet()
        },
    createdAtEpochMillis = createdAtEpochMillis,
    attempts = attempts,
    lastError = lastError,
)
