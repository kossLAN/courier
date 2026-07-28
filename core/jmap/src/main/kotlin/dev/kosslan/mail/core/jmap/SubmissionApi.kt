package dev.kosslan.mail.core.jmap

import dev.kosslan.mail.core.common.Clock
import java.time.Instant
import kotlin.math.ceil
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Attachment metadata included while creating an outgoing Email object. */
public data class OutgoingAttachment(
    public val blobId: String,
    public val type: String,
    public val name: String,
    public val size: Long? = null,
    public val disposition: String = "attachment",
    public val cid: String? = null,
)

/** Complete outgoing message content accepted by [SubmissionApi]. */
public data class OutgoingEmail(
    public val from: List<EmailAddressDto>,
    public val to: List<EmailAddressDto>,
    public val cc: List<EmailAddressDto> = emptyList(),
    public val bcc: List<EmailAddressDto> = emptyList(),
    public val subject: String,
    public val htmlBody: String? = null,
    public val textBody: String? = null,
    public val attachments: List<OutgoingAttachment> = emptyList(),
    public val inReplyTo: String? = null,
    public val references: String? = null,
)

/** Identifiers and schedule state returned after creating a submission. */
public data class SendEmailResult(
    public val scheduled: Boolean,
    public val sendAt: String? = null,
    public val emailId: String? = null,
    public val emailSubmissionId: String? = null,
)

/** Pending FUTURERELEASE submission joined with display fields from its email. */
public data class ScheduledEmail(
    public val emailSubmissionId: String,
    public val emailId: String,
    public val identityId: String,
    public val threadId: String? = null,
    public val sendAt: String,
    public val undoStatus: String? = null,
    public val subject: String? = null,
    public val to: List<EmailAddressDto> = emptyList(),
    public val from: List<EmailAddressDto> = emptyList(),
    public val preview: String? = null,
)

/** Typed outgoing Email/set and EmailSubmission/set operations. */
public class SubmissionApi(
    private val client: JmapClient,
    private val clock: Clock = Clock.System,
) {
    /**
     * Creates an email and its submission atomically in one JMAP request.
     *
     * A positive [holdForSeconds] sends an explicit SMTP `HOLDFOR` envelope.
     * Stalwart requires that envelope for FUTURERELEASE; deriving it from the
     * identity silently drops the parameter.
     */
    public suspend fun sendEmail(
        email: OutgoingEmail,
        identityId: String,
        sentMailboxId: String,
        holdForSeconds: Double? = null,
    ): SendEmailResult {
        val builder = JmapRequestBuilder()
        val emailCall =
            builder.call(
                EmailSetMethod,
                EmailSetArgs(
                    accountId = client.accountId,
                    create = mapOf(EMAIL_CREATION_ID to email.toCreateJson(sentMailboxId)),
                ),
            )
        val submissionCall =
            builder.call(
                EmailSubmissionSetMethod,
                EmailSubmissionSetArgs(
                    accountId = client.accountId,
                    create =
                        mapOf(
                            SUBMISSION_CREATION_ID to
                                EmailSubmissionCreate(
                                    emailId = "#$EMAIL_CREATION_ID",
                                    identityId = identityId,
                                    envelope = email.holdEnvelope(holdForSeconds),
                                ),
                        ),
                ),
            )
        val response = client.execute(builder.build())
        val emailResponse = response[emailCall]
        val submissionResponse = response[submissionCall]
        emailResponse.notCreated[EMAIL_CREATION_ID]?.raiseSubmissionSetError()
        submissionResponse.notCreated[SUBMISSION_CREATION_ID]?.raiseSubmissionSetError()
        val submission = submissionResponse.created[SUBMISSION_CREATION_ID]
        return SendEmailResult(
            scheduled = holdForSeconds != null && holdForSeconds > 0,
            sendAt = submission?.sendAt,
            emailId = emailResponse.created[EMAIL_CREATION_ID]?.id,
            emailSubmissionId = submission?.id,
        )
    }

    /**
     * Creates or replaces the server copy of a draft email in one atomic
     * Email/set, returning the created draft's id. A [replaceEmailId] that no
     * longer exists is ignored — the previous copy was already removed.
     */
    public suspend fun saveDraft(
        email: OutgoingEmail,
        draftMailboxId: String,
        replaceEmailId: String? = null,
    ): String {
        val response =
            client.request {
                call(
                    EmailSetMethod,
                    EmailSetArgs(
                        accountId = client.accountId,
                        create =
                            mapOf(
                                EMAIL_CREATION_ID to
                                    email.toCreateJson(draftMailboxId, draft = true),
                            ),
                        destroy = replaceEmailId?.let(::listOf),
                    ),
                )
            }
        response.notCreated[EMAIL_CREATION_ID]?.raiseSubmissionSetError()
        return checkNotNull(response.created[EMAIL_CREATION_ID]?.id) {
            "Email/set acknowledged no created draft"
        }
    }

    /** Lists future pending submissions when FUTURERELEASE is available. */
    public suspend fun listScheduledEmails(): List<ScheduledEmail> = if (client.hasDelayedSend()) {
        val ids =
            client
                .request {
                    call(
                        EmailSubmissionQueryMethod,
                        EmailSubmissionQueryArgs(
                            accountId = client.accountId,
                            limit = MAX_SCHEDULED_SUBMISSIONS,
                        ),
                    )
                }.ids
        if (ids.isEmpty()) emptyList() else getScheduledEmails(ids)
    } else {
        emptyList()
    }

    /** Cancels a pending submission while retaining its held Sent copy. */
    public suspend fun cancelScheduledSend(emailSubmissionId: String) {
        val response =
            client.request {
                call(
                    EmailSubmissionSetMethod,
                    EmailSubmissionSetArgs(
                        accountId = client.accountId,
                        update =
                            mapOf(
                                emailSubmissionId to
                                    EmailSubmissionPatch(undoStatus = CANCELED_STATUS),
                            ),
                    ),
                )
            }
        response.notUpdated[emailSubmissionId]?.raiseSubmissionSetError()
    }

    private suspend fun getScheduledEmails(ids: List<String>): List<ScheduledEmail> {
        val submissions =
            client
                .request {
                    call(
                        EmailSubmissionGetMethod,
                        EmailSubmissionGetArgs(
                            accountId = client.accountId,
                            ids = ids,
                            properties = SUBMISSION_DISPLAY_PROPERTIES,
                        ),
                    )
                }.list
                .filter { submission ->
                    val sendAt = submission.sendAt?.toInstantOrNull()
                    submission.undoStatus == PENDING_STATUS &&
                        sendAt != null &&
                        sendAt.toEpochMilli() > clock.nowEpochMillis()
                }
        return if (submissions.isEmpty()) {
            emptyList()
        } else {
            joinScheduledEmails(submissions)
        }
    }

    private suspend fun joinScheduledEmails(
        submissions: List<EmailSubmissionDto>,
    ): List<ScheduledEmail> {
        val details =
            client
                .request {
                    call(
                        ScheduledEmailGetMethod,
                        EmailGetArgs(
                            accountId = client.accountId,
                            ids = submissions.map(EmailSubmissionDto::emailId).distinct(),
                            properties = SCHEDULED_EMAIL_PROPERTIES,
                        ),
                    )
                }.list
                .associateBy(ScheduledEmailDetailDto::id)
        return submissions
            .mapNotNull { submission -> submission.toScheduledEmail(details[submission.emailId]) }
            .sortedBy(ScheduledEmail::sendAt)
    }
}

private fun EmailSubmissionDto.toScheduledEmail(
    detail: ScheduledEmailDetailDto?,
): ScheduledEmail? {
    val scheduledAt = sendAt ?: return null
    return ScheduledEmail(
        emailSubmissionId = id,
        emailId = emailId,
        identityId = identityId,
        threadId = threadId ?: detail?.threadId,
        sendAt = scheduledAt,
        undoStatus = undoStatus,
        subject = detail?.subject,
        to = detail?.to.orEmpty(),
        from = detail?.from.orEmpty(),
        preview = detail?.preview,
    )
}

private fun String.toInstantOrNull(): Instant? = runCatching { Instant.parse(this) }.getOrNull()

private fun OutgoingEmail.toCreateJson(mailboxId: String, draft: Boolean = false): JsonObject =
    buildJsonObject {
        put("from", from.toAddressArray())
        put("to", to.toAddressArray())
        if (cc.isNotEmpty()) put("cc", cc.toAddressArray())
        if (bcc.isNotEmpty()) put("bcc", bcc.toAddressArray())
        put("subject", JsonPrimitive(subject))
        put("mailboxIds", buildJsonObject { put(mailboxId, JsonPrimitive(true)) })
        put(
            "keywords",
            buildJsonObject {
                put("\$seen", JsonPrimitive(true))
                if (draft) put("\$draft", JsonPrimitive(true))
            },
        )
        putBodies(this@toCreateJson)
        if (attachments.isNotEmpty()) put("attachments", attachments.toAttachmentArray())
        inReplyTo?.let { messageId ->
            put("header:In-Reply-To:asText", JsonPrimitive(messageId))
            put(
                "header:References:asText",
                JsonPrimitive(references ?: messageId),
            )
        }
    }

private fun kotlinx.serialization.json.JsonObjectBuilder.putBodies(email: OutgoingEmail) {
    val values =
        buildJsonObject {
            email.htmlBody?.let { html ->
                put("html", buildJsonObject { put("value", JsonPrimitive(html)) })
            }
            if (email.textBody != null || email.htmlBody == null) {
                put(
                    "text",
                    buildJsonObject {
                        put("value", JsonPrimitive(email.textBody.orEmpty()))
                    },
                )
            }
        }
    email.htmlBody?.let {
        put("htmlBody", bodyPartArray("html", "text/html"))
    }
    if (email.textBody != null || email.htmlBody == null) {
        put("textBody", bodyPartArray("text", "text/plain"))
    }
    put("bodyValues", values)
}

private fun bodyPartArray(partId: String, type: String): JsonArray = buildJsonArray {
    add(
        buildJsonObject {
            put("partId", JsonPrimitive(partId))
            put("type", JsonPrimitive(type))
        },
    )
}

private fun List<EmailAddressDto>.toAddressArray(): JsonArray = JsonArray(
    map { address ->
        buildJsonObject {
            address.name?.let { put("name", JsonPrimitive(it)) }
            put("email", JsonPrimitive(address.email))
        }
    },
)

private fun List<OutgoingAttachment>.toAttachmentArray(): JsonArray = JsonArray(
    map { attachment ->
        buildJsonObject {
            put("blobId", JsonPrimitive(attachment.blobId))
            put("type", JsonPrimitive(attachment.type))
            put("name", JsonPrimitive(attachment.name))
            put("disposition", JsonPrimitive(attachment.disposition))
            attachment.size?.let { put("size", JsonPrimitive(it)) }
            attachment.cid?.let { put("cid", JsonPrimitive(it)) }
        }
    },
)

private fun OutgoingEmail.holdEnvelope(holdForSeconds: Double?): SubmissionEnvelope? {
    if (holdForSeconds == null || holdForSeconds <= 0) {
        return null
    }
    val sender = from.firstOrNull()?.email.orEmpty()
    val recipients =
        (to + cc + bcc)
            .map(EmailAddressDto::email)
            .map(String::trim)
            .filter(String::isNotEmpty)
            .map(::SubmissionEnvelopeAddress)
    return SubmissionEnvelope(
        mailFrom =
            SubmissionEnvelopeAddress(
                email = sender,
                parameters = mapOf(HOLD_FOR_PARAMETER to ceil(holdForSeconds).toLong().toString()),
            ),
        rcptTo = recipients,
    )
}

private fun JsonObject.raiseSubmissionSetError(): Nothing {
    val type = this["type"]?.jsonPrimitive?.content ?: "serverFail"
    val description = this["description"]?.jsonPrimitive?.content
    throw MethodErrorException(type, description, this)
}

private const val EMAIL_CREATION_ID = "draft"
private const val SUBMISSION_CREATION_ID = "sub-1"
private const val HOLD_FOR_PARAMETER = "HOLDFOR"
private const val PENDING_STATUS = "pending"
private const val CANCELED_STATUS = "canceled"
private const val MAX_SCHEDULED_SUBMISSIONS = 200
private val SUBMISSION_DISPLAY_PROPERTIES =
    listOf("id", "emailId", "identityId", "threadId", "sendAt", "undoStatus")
private val SCHEDULED_EMAIL_PROPERTIES =
    listOf("id", "subject", "to", "from", "preview", "threadId")
