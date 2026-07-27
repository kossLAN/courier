package dev.kosslan.mail.core.jmap

import dev.kosslan.mail.core.jmap.stalwart.BodyLimits
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
internal data class MailboxGetArgs(val accountId: String, val ids: List<String>? = null)

@Serializable
internal data class MailboxGetReferenceArgs(
    val accountId: String,
    @SerialName("#ids") val ids: ResultReference,
)

@Serializable
internal data class MailboxGetResponse(
    val accountId: String,
    val state: String,
    val list: List<MailboxDto>,
    val notFound: List<String> = emptyList(),
)

internal data object MailboxGetMethod : JmapMethod<MailboxGetArgs, MailboxGetResponse> {
    override val name: String = "Mailbox/get"
    override val capability: String = JmapCapabilities.MAIL
    override val argumentsSerializer = MailboxGetArgs.serializer()
    override val responseSerializer = MailboxGetResponse.serializer()
}

internal data object MailboxGetReferenceMethod :
    JmapMethod<MailboxGetReferenceArgs, MailboxGetResponse> {
    override val name: String = "Mailbox/get"
    override val capability: String = JmapCapabilities.MAIL
    override val argumentsSerializer = MailboxGetReferenceArgs.serializer()
    override val responseSerializer = MailboxGetResponse.serializer()
}

@Serializable
internal data class MailboxChangesArgs(
    val accountId: String,
    val sinceState: String,
    val maxChanges: Int,
)

@Serializable
internal data class MailboxChangesResponse(
    val accountId: String,
    val oldState: String,
    val newState: String,
    val hasMoreChanges: Boolean,
    val created: List<String>,
    val updated: List<String>,
    val destroyed: List<String>,
)

internal data object MailboxChangesMethod :
    JmapMethod<MailboxChangesArgs, MailboxChangesResponse> {
    override val name: String = "Mailbox/changes"
    override val capability: String = JmapCapabilities.MAIL
    override val argumentsSerializer = MailboxChangesArgs.serializer()
    override val responseSerializer = MailboxChangesResponse.serializer()
}

@Serializable
internal data class EmailQueryArgs(
    val accountId: String,
    val filter: JsonObject,
    val sort: List<EmailComparator>,
    val position: Int,
    val limit: Int,
    val calculateTotal: Boolean,
)

@Serializable
internal data class EmailQueryResponse(
    val accountId: String,
    val queryState: String,
    val canCalculateChanges: Boolean,
    val position: Int,
    val ids: List<String>,
    val total: Int,
    val limit: Int? = null,
)

internal data object EmailQueryMethod : JmapMethod<EmailQueryArgs, EmailQueryResponse> {
    override val name: String = "Email/query"
    override val capability: String = JmapCapabilities.MAIL
    override val argumentsSerializer = EmailQueryArgs.serializer()
    override val responseSerializer = EmailQueryResponse.serializer()
}

@Serializable
internal data class EmailQueryChangesArgs(
    val accountId: String,
    val filter: JsonObject,
    val sort: List<EmailComparator>,
    val sinceQueryState: String,
    val maxChanges: Int,
    val calculateTotal: Boolean,
)

@Serializable
internal data class EmailQueryAddedDto(val id: String, val index: Int)

@Serializable
internal data class EmailQueryChangesResponse(
    val accountId: String,
    val oldQueryState: String,
    val newQueryState: String,
    val total: Int,
    val removed: List<String>,
    val added: List<EmailQueryAddedDto>,
    val hasMoreChanges: Boolean = false,
)

internal data object EmailQueryChangesMethod :
    JmapMethod<EmailQueryChangesArgs, EmailQueryChangesResponse> {
    override val name: String = "Email/queryChanges"
    override val capability: String = JmapCapabilities.MAIL
    override val argumentsSerializer = EmailQueryChangesArgs.serializer()
    override val responseSerializer = EmailQueryChangesResponse.serializer()
}

@Serializable
internal data class EmailGetArgs(
    val accountId: String,
    val ids: List<String>,
    val properties: List<String>,
    val fetchHTMLBodyValues: Boolean? = null,
    val fetchTextBodyValues: Boolean? = null,
    val fetchAllBodyValues: Boolean? = null,
    val maxBodyValueBytes: Int? = null,
)

@Serializable
internal data class EmailGetResponse(
    val accountId: String,
    val state: String,
    val list: List<EmailDto>,
    val notFound: List<String> = emptyList(),
)

internal data object EmailGetMethod : JmapMethod<EmailGetArgs, EmailGetResponse> {
    override val name: String = "Email/get"
    override val capability: String = JmapCapabilities.MAIL
    override val argumentsSerializer = EmailGetArgs.serializer()
    override val responseSerializer = EmailGetResponse.serializer()
}

@Serializable
internal data class EmailGetReferenceArgs(
    val accountId: String,
    @SerialName("#ids") val ids: ResultReference,
    val properties: List<String>,
)

internal data object EmailGetReferenceMethod :
    JmapMethod<EmailGetReferenceArgs, EmailGetResponse> {
    override val name: String = "Email/get"
    override val capability: String = JmapCapabilities.MAIL
    override val argumentsSerializer = EmailGetReferenceArgs.serializer()
    override val responseSerializer = EmailGetResponse.serializer()
}

@Serializable
internal data class EmailChangesArgs(
    val accountId: String,
    val sinceState: String,
    val maxChanges: Int,
)

@Serializable
internal data class EmailChangesResponse(
    val accountId: String,
    val oldState: String,
    val newState: String,
    val hasMoreChanges: Boolean,
    val created: List<String>,
    val updated: List<String>,
    val destroyed: List<String>,
)

internal data object EmailChangesMethod : JmapMethod<EmailChangesArgs, EmailChangesResponse> {
    override val name: String = "Email/changes"
    override val capability: String = JmapCapabilities.MAIL
    override val argumentsSerializer = EmailChangesArgs.serializer()
    override val responseSerializer = EmailChangesResponse.serializer()
}

@Serializable
internal data class EmailSetArgs(
    val accountId: String,
    val create: Map<String, JsonObject>? = null,
    val update: Map<String, JsonObject>? = null,
    val destroy: List<String>? = null,
)

@Serializable
internal data class EmailSetCreated(val id: String)

@Serializable
internal data class EmailSetResponse(
    val accountId: String = "",
    val oldState: String = "",
    val newState: String = "",
    val created: Map<String, EmailSetCreated> = emptyMap(),
    val updated: Map<String, JsonObject?> = emptyMap(),
    val destroyed: List<String> = emptyList(),
    val notCreated: Map<String, JsonObject> = emptyMap(),
    val notUpdated: Map<String, JsonObject> = emptyMap(),
    val notDestroyed: Map<String, JsonObject> = emptyMap(),
)

internal data object EmailSetMethod : JmapMethod<EmailSetArgs, EmailSetResponse> {
    override val name: String = "Email/set"
    override val capability: String = JmapCapabilities.MAIL
    override val argumentsSerializer = EmailSetArgs.serializer()
    override val responseSerializer = EmailSetResponse.serializer()
}

@Serializable
internal data class ThreadGetArgs(val accountId: String, val ids: List<String>)

@Serializable
internal data class ThreadGetResponse(
    val accountId: String,
    val state: String,
    val list: List<ThreadDto>,
    val notFound: List<String> = emptyList(),
)

internal data object ThreadGetMethod : JmapMethod<ThreadGetArgs, ThreadGetResponse> {
    override val name: String = "Thread/get"
    override val capability: String = JmapCapabilities.MAIL
    override val argumentsSerializer = ThreadGetArgs.serializer()
    override val responseSerializer = ThreadGetResponse.serializer()
}

internal fun fullEmailGetArgs(accountId: String, ids: List<String>): EmailGetArgs = EmailGetArgs(
    accountId = accountId,
    ids = ids,
    properties = EMAIL_FULL_PROPERTIES,
    fetchHTMLBodyValues = true,
    fetchTextBodyValues = true,
    fetchAllBodyValues = BodyLimits.FETCH_ALL_BODY_VALUES,
    maxBodyValueBytes = BodyLimits.MAX_BODY_VALUE_BYTES,
)

internal val EMAIL_LIST_PROPERTIES =
    listOf(
        "id",
        "threadId",
        "mailboxIds",
        "keywords",
        "size",
        "receivedAt",
        "from",
        "to",
        "cc",
        "subject",
        "preview",
        "hasAttachment",
    )
internal val EMAIL_FULL_PROPERTIES =
    EMAIL_LIST_PROPERTIES +
        listOf(
            "bodyStructure",
            "textBody",
            "htmlBody",
            "bodyValues",
            "attachments",
            "blobId",
            "bcc",
            "replyTo",
            "sentAt",
            // RFC 8621 4.1.3 makes messageId and references mandatory Email
            // properties. The generic `header:...:asText` form is optional and
            // restricted to fields RFC 5322 does not define, so asking for
            // Message-ID that way earns an invalidArguments rejection from a
            // strict server — and RFC 8620 5.1 fails the whole Email/get with
            // it, leaving every message body unreadable.
            "messageId",
            "references",
        )
