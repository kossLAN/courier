package dev.kosslan.mail.core.jmap

import dev.kosslan.mail.core.jmap.stalwart.EmailFilterBuilder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Mailbox/get result with the state token needed by later delta synchronization. */
public data class MailboxGetResult(public val list: List<MailboxDto>, public val state: String)

/** Mailbox objects and removals returned by one incremental state transition. */
public data class MailboxDeltaResult(
    public val changed: List<MailboxDto>,
    public val destroyed: List<String>,
    public val newState: String,
)

/** Email/query page and query state. */
public data class EmailQueryResult(
    public val ids: List<String>,
    public val total: Int,
    public val queryState: String,
    public val canCalculateChanges: Boolean,
)

/** Email/get result with the state token needed by later delta synchronization. */
public data class EmailGetResult(public val list: List<EmailDto>, public val state: String)

/** One query-list insertion returned by Email/queryChanges. */
public data class EmailQueryChange(public val id: String, public val index: Int)

/** Complete delta needed to reconcile one cached mailbox window. */
public data class EmailDeltaResult(
    public val oldQueryState: String,
    public val newQueryState: String,
    public val total: Int,
    public val removed: List<String>,
    public val added: List<EmailQueryChange>,
    public val changedEmails: List<EmailDto>,
    public val destroyed: List<String>,
    public val newEmailState: String,
)

/** Typed RFC 8621 read operations for one connected [JmapClient]. */
public class MailApi(private val client: JmapClient) {
    /** Fetches every mailbox in the client's primary mail account. */
    public suspend fun getMailboxes(): MailboxGetResult {
        val response =
            client.request {
                call(MailboxGetMethod, MailboxGetArgs(client.accountId))
            }
        return MailboxGetResult(response.list, response.state)
    }

    /**
     * Fetches changed mailbox objects from [sinceState] in one JMAP request.
     *
     * Returns `null` when the server cannot calculate or truncates the delta.
     */
    public suspend fun syncMailboxDeltas(
        sinceState: String,
        maxChanges: Int = DEFAULT_MAX_CHANGES,
    ): MailboxDeltaResult? = MailboxDeltaReader(client).sync(sinceState, maxChanges)

    /** Queries one mailbox using stable received-date ordering by default. */
    public suspend fun queryEmails(
        mailboxId: String,
        options: EmailQueryOptions = EmailQueryOptions(),
    ): EmailQueryResult {
        val filter =
            EmailFilterBuilder.build(
                mailboxId = mailboxId,
                userFilter = options.filter?.toJsonObject(),
            )
        val response =
            client.request {
                call(
                    EmailQueryMethod,
                    EmailQueryArgs(
                        accountId = client.accountId,
                        filter = filter,
                        sort = options.sort,
                        position = options.position,
                        limit = options.limit,
                        calculateTotal = true,
                    ),
                )
            }
        return EmailQueryResult(
            ids = response.ids,
            total = response.total,
            queryState = response.queryState,
            canCalculateChanges = response.canCalculateChanges,
        )
    }

    /** Fetches list-view fields for [ids]. */
    public suspend fun getEmails(ids: List<String>): EmailGetResult {
        val response =
            client.request {
                call(
                    EmailGetMethod,
                    EmailGetArgs(
                        accountId = client.accountId,
                        ids = ids,
                        properties = EMAIL_LIST_PROPERTIES,
                    ),
                )
            }
        return EmailGetResult(response.list, response.state)
    }

    /**
     * Fetches query membership and object changes in one request.
     *
     * Returns `null` when Stalwart reports `cannotCalculateChanges` or a
     * truncated change set, which requires the caller to rebuild its window.
     */
    public suspend fun syncEmailDeltas(
        mailboxId: String,
        sinceQueryState: String,
        sinceEmailState: String?,
        maxChanges: Int = DEFAULT_MAX_CHANGES,
    ): EmailDeltaResult? = EmailDeltaReader(client).sync(
        mailboxId = mailboxId,
        sinceQueryState = sinceQueryState,
        sinceEmailState = sinceEmailState,
        maxChanges = maxChanges,
    )

    /** Replaces the complete keyword set for [emailId]. */
    public suspend fun setKeywords(emailId: String, keywords: Set<String>) {
        client.setEmail(
            emailId,
            buildJsonObject {
                put(
                    "keywords",
                    buildJsonObject {
                        keywords.forEach { keyword -> put(keyword, JsonPrimitive(true)) }
                    },
                )
            },
        )
    }

    /** Replaces the complete mailbox membership set for [emailId]. */
    public suspend fun setMailboxes(emailId: String, mailboxIds: Set<String>) {
        client.setEmail(
            emailId,
            buildJsonObject {
                put(
                    "mailboxIds",
                    buildJsonObject {
                        mailboxIds.forEach { mailboxId -> put(mailboxId, JsonPrimitive(true)) }
                    },
                )
            },
        )
    }

    /** Permanently destroys [emailId]. */
    public suspend fun destroyEmail(emailId: String) {
        val response =
            client.request {
                call(
                    EmailSetMethod,
                    EmailSetArgs(accountId = client.accountId, destroy = listOf(emailId)),
                )
            }
        response.notDestroyed[emailId]?.raiseSetError()
    }

    /** Fetches the complete renderable message body for [id]. */
    public suspend fun getFullEmail(id: String): EmailDto {
        val response =
            client.request {
                call(
                    EmailGetMethod,
                    fullEmailGetArgs(client.accountId, listOf(id)),
                )
            }
        return response.list.firstOrNull()
            ?: throw ProtocolException("Email $id was not found")
    }

    /** Fetches one thread and its ordered email ids. */
    public suspend fun getThread(threadId: String): ThreadDto {
        val response =
            client.request {
                call(
                    ThreadGetMethod,
                    ThreadGetArgs(client.accountId, listOf(threadId)),
                )
            }
        return response.list.firstOrNull()
            ?: throw ProtocolException("Thread $threadId was not found")
    }
}

private suspend fun JmapClient.setEmail(emailId: String, patch: JsonObject) {
    val response =
        request {
            call(
                EmailSetMethod,
                EmailSetArgs(
                    accountId = accountId,
                    update = mapOf(emailId to patch),
                ),
            )
        }
    response.notUpdated[emailId]?.raiseSetError()
}

private fun JsonObject.raiseSetError(): Nothing {
    val type = this["type"]?.jsonPrimitive?.content ?: "serverFail"
    val description = this["description"]?.jsonPrimitive?.content
    throw MethodErrorException(type, description, this)
}

internal const val DEFAULT_MAX_CHANGES: Int = 1_000
