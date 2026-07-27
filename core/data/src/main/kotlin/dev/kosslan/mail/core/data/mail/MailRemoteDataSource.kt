package dev.kosslan.mail.core.data.mail

import dev.kosslan.mail.core.jmap.BlobClient
import dev.kosslan.mail.core.jmap.EmailDeltaResult
import dev.kosslan.mail.core.jmap.EmailDto
import dev.kosslan.mail.core.jmap.EmailGetResult
import dev.kosslan.mail.core.jmap.EmailQueryOptions
import dev.kosslan.mail.core.jmap.EmailQueryResult
import dev.kosslan.mail.core.jmap.MailApi
import dev.kosslan.mail.core.jmap.MailboxDeltaResult
import dev.kosslan.mail.core.jmap.MailboxGetResult
import dev.kosslan.mail.core.jmap.ThreadDto

@Suppress("TooManyFunctions") // Fakeable account JMAP port.
internal interface MailRemoteDataSource {
    suspend fun getMailboxes(): MailboxGetResult

    suspend fun syncMailboxDeltas(sinceState: String): MailboxDeltaResult?

    suspend fun queryEmails(mailboxId: String, options: EmailQueryOptions): EmailQueryResult

    suspend fun getEmails(ids: List<String>): EmailGetResult

    suspend fun syncEmailDeltas(
        mailboxId: String,
        sinceQueryState: String,
        sinceEmailState: String?,
    ): EmailDeltaResult?

    suspend fun setKeywords(emailId: String, keywords: Set<String>)

    suspend fun setMailboxes(emailId: String, mailboxIds: Set<String>)

    suspend fun destroyEmail(emailId: String)

    suspend fun getFullEmail(id: String): EmailDto

    suspend fun getThread(threadId: String): ThreadDto

    suspend fun downloadBlob(blobId: String, name: String, type: String): ByteArray
}

@Suppress("TooManyFunctions") // One-step MailApi and BlobClient adapter.
internal class JmapMailRemoteDataSource(
    private val api: MailApi,
    private val blobClient: BlobClient,
) : MailRemoteDataSource {
    override suspend fun getMailboxes(): MailboxGetResult = api.getMailboxes()

    override suspend fun syncMailboxDeltas(sinceState: String): MailboxDeltaResult? =
        api.syncMailboxDeltas(sinceState)

    override suspend fun queryEmails(
        mailboxId: String,
        options: EmailQueryOptions,
    ): EmailQueryResult = api.queryEmails(mailboxId, options)

    override suspend fun getEmails(ids: List<String>): EmailGetResult = api.getEmails(ids)

    override suspend fun syncEmailDeltas(
        mailboxId: String,
        sinceQueryState: String,
        sinceEmailState: String?,
    ): EmailDeltaResult? = api.syncEmailDeltas(mailboxId, sinceQueryState, sinceEmailState)

    override suspend fun setKeywords(emailId: String, keywords: Set<String>) {
        api.setKeywords(emailId, keywords)
    }

    override suspend fun setMailboxes(emailId: String, mailboxIds: Set<String>) {
        api.setMailboxes(emailId, mailboxIds)
    }

    override suspend fun destroyEmail(emailId: String) {
        api.destroyEmail(emailId)
    }

    override suspend fun getFullEmail(id: String): EmailDto = api.getFullEmail(id)

    override suspend fun getThread(threadId: String): ThreadDto = api.getThread(threadId)

    override suspend fun downloadBlob(blobId: String, name: String, type: String): ByteArray =
        blobClient.download(blobId, name, type)
}
