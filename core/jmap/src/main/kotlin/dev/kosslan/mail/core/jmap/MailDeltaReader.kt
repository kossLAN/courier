package dev.kosslan.mail.core.jmap

import dev.kosslan.mail.core.jmap.stalwart.EmailFilterBuilder

internal class MailboxDeltaReader(private val client: JmapClient) {
    suspend fun sync(sinceState: String, maxChanges: Int): MailboxDeltaResult? {
        val calls = mailboxChangeCalls(sinceState, maxChanges)
        val response = client.execute(calls.builder.build())
        val delta = response.orCannotCalculate(calls.changes)
        return if (delta == null || delta.hasMoreChanges) {
            null
        } else {
            MailboxDeltaResult(
                changed =
                    (response[calls.created].list + response[calls.updated].list)
                        .distinctBy(MailboxDto::id),
                destroyed = delta.destroyed,
                newState = delta.newState,
            )
        }
    }

    private fun mailboxChangeCalls(sinceState: String, maxChanges: Int): MailboxChangeCalls {
        val builder = JmapRequestBuilder()
        val changes =
            builder.call(
                MailboxChangesMethod,
                MailboxChangesArgs(client.accountId, sinceState, maxChanges),
            )
        return MailboxChangeCalls(
            builder = builder,
            changes = changes,
            created =
                builder.call(
                    MailboxGetReferenceMethod,
                    MailboxGetReferenceArgs(client.accountId, changes.ref("/created")),
                ),
            updated =
                builder.call(
                    MailboxGetReferenceMethod,
                    MailboxGetReferenceArgs(client.accountId, changes.ref("/updated")),
                ),
        )
    }
}

internal class EmailDeltaReader(private val client: JmapClient) {
    suspend fun sync(
        mailboxId: String,
        sinceQueryState: String,
        sinceEmailState: String?,
        maxChanges: Int,
    ): EmailDeltaResult? {
        val calls =
            emailDeltaCalls(
                mailboxId = mailboxId,
                sinceQueryState = sinceQueryState,
                sinceEmailState = sinceEmailState,
                maxChanges = maxChanges,
            )
        val response = client.execute(calls.builder.build())
        val query = response.orCannotCalculate(calls.queryChanges)
        return if (query == null || query.hasMoreChanges) {
            null
        } else {
            response.toEmailDelta(calls, query)
        }
    }

    private fun JmapResponse.toEmailDelta(
        calls: EmailDeltaCalls,
        query: EmailQueryChangesResponse,
    ): EmailDeltaResult? {
        val addedEmails = this[calls.added]
        val objectDelta =
            if (calls.emailChanges == null) {
                ObjectDelta(
                    emails = emptyList(),
                    destroyed = emptyList(),
                    newState = addedEmails.state,
                )
            } else {
                objectDelta(calls.emailChanges)
            }
        return if (objectDelta == null) {
            null
        } else {
            EmailDeltaResult(
                oldQueryState = query.oldQueryState,
                newQueryState = query.newQueryState,
                total = query.total,
                removed = query.removed,
                added = query.added.map { EmailQueryChange(it.id, it.index) },
                changedEmails =
                    (addedEmails.list + objectDelta.emails)
                        .distinctBy(EmailDto::id),
                destroyed = objectDelta.destroyed,
                newEmailState = objectDelta.newState,
            )
        }
    }

    private fun emailDeltaCalls(
        mailboxId: String,
        sinceQueryState: String,
        sinceEmailState: String?,
        maxChanges: Int,
    ): EmailDeltaCalls {
        val builder = JmapRequestBuilder()
        val queryChanges =
            builder.call(
                EmailQueryChangesMethod,
                EmailQueryChangesArgs(
                    accountId = client.accountId,
                    filter = EmailFilterBuilder.build(mailboxId, null),
                    sort = DEFAULT_EMAIL_SORT,
                    sinceQueryState = sinceQueryState,
                    maxChanges = maxChanges,
                    calculateTotal = true,
                ),
            )
        return EmailDeltaCalls(
            builder = builder,
            queryChanges = queryChanges,
            added =
                builder.call(
                    EmailGetReferenceMethod,
                    EmailGetReferenceArgs(
                        accountId = client.accountId,
                        ids = queryChanges.ref("/added/*/id"),
                        properties = EMAIL_LIST_PROPERTIES,
                    ),
                ),
            emailChanges =
                sinceEmailState?.let { state ->
                    builder.emailChangeCalls(client.accountId, state, maxChanges)
                },
        )
    }
}

private data class MailboxChangeCalls(
    val builder: JmapRequestBuilder,
    val changes: JmapCall<MailboxChangesResponse>,
    val created: JmapCall<MailboxGetResponse>,
    val updated: JmapCall<MailboxGetResponse>,
)

private data class EmailDeltaCalls(
    val builder: JmapRequestBuilder,
    val queryChanges: JmapCall<EmailQueryChangesResponse>,
    val added: JmapCall<EmailGetResponse>,
    val emailChanges: EmailChangeCalls?,
)

private data class EmailChangeCalls(
    val changes: JmapCall<EmailChangesResponse>,
    val created: JmapCall<EmailGetResponse>,
    val updated: JmapCall<EmailGetResponse>,
)

private data class ObjectDelta(
    val emails: List<EmailDto>,
    val destroyed: List<String>,
    val newState: String,
)

private fun JmapRequestBuilder.emailChangeCalls(
    accountId: String,
    sinceState: String,
    maxChanges: Int,
): EmailChangeCalls {
    val changes = call(EmailChangesMethod, EmailChangesArgs(accountId, sinceState, maxChanges))
    return EmailChangeCalls(
        changes = changes,
        created =
            call(
                EmailGetReferenceMethod,
                EmailGetReferenceArgs(
                    accountId,
                    changes.ref("/created"),
                    EMAIL_LIST_PROPERTIES,
                ),
            ),
        updated =
            call(
                EmailGetReferenceMethod,
                EmailGetReferenceArgs(
                    accountId,
                    changes.ref("/updated"),
                    EMAIL_LIST_PROPERTIES,
                ),
            ),
    )
}

private fun JmapResponse.objectDelta(calls: EmailChangeCalls): ObjectDelta? {
    val changes = orCannotCalculate(calls.changes)
    return if (changes == null || changes.hasMoreChanges) {
        null
    } else {
        ObjectDelta(
            emails = this[calls.created].list + this[calls.updated].list,
            destroyed = changes.destroyed,
            newState = changes.newState,
        )
    }
}

private fun <Response> JmapResponse.orCannotCalculate(call: JmapCall<Response>): Response? = try {
    this[call]
} catch (error: MethodErrorException) {
    if (error.type == CANNOT_CALCULATE_CHANGES) null else throw error
}

private const val CANNOT_CALCULATE_CHANGES = "cannotCalculateChanges"
private val DEFAULT_EMAIL_SORT = listOf(EmailComparator("receivedAt", isAscending = false))
