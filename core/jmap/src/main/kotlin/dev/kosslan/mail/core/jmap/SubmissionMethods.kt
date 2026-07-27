package dev.kosslan.mail.core.jmap

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
internal data class EmailSubmissionCreate(
    val emailId: String,
    val identityId: String,
    val envelope: SubmissionEnvelope? = null,
)

@Serializable
internal data class SubmissionEnvelope(
    val mailFrom: SubmissionEnvelopeAddress,
    val rcptTo: List<SubmissionEnvelopeAddress>,
)

@Serializable
internal data class SubmissionEnvelopeAddress(
    val email: String,
    val parameters: Map<String, String>? = null,
)

@Serializable
internal data class EmailSubmissionPatch(val undoStatus: String)

@Serializable
internal data class EmailSubmissionSetArgs(
    val accountId: String,
    val create: Map<String, EmailSubmissionCreate>? = null,
    val update: Map<String, EmailSubmissionPatch>? = null,
)

@Serializable
internal data class EmailSubmissionCreated(
    val id: String,
    val emailId: String? = null,
    val identityId: String? = null,
    val sendAt: String? = null,
    val undoStatus: String? = null,
)

@Serializable
internal data class EmailSubmissionSetResponse(
    val accountId: String = "",
    val oldState: String = "",
    val newState: String = "",
    val created: Map<String, EmailSubmissionCreated> = emptyMap(),
    val updated: Map<String, JsonObject?> = emptyMap(),
    val notCreated: Map<String, JsonObject> = emptyMap(),
    val notUpdated: Map<String, JsonObject> = emptyMap(),
)

internal data object EmailSubmissionSetMethod :
    JmapMethod<EmailSubmissionSetArgs, EmailSubmissionSetResponse> {
    override val name: String = "EmailSubmission/set"
    override val capability: String = JmapCapabilities.SUBMISSION
    override val argumentsSerializer = EmailSubmissionSetArgs.serializer()
    override val responseSerializer = EmailSubmissionSetResponse.serializer()
}

@Serializable
internal data class EmailSubmissionQueryArgs(val accountId: String, val limit: Int)

@Serializable
internal data class EmailSubmissionQueryResponse(
    val accountId: String = "",
    val queryState: String = "",
    val canCalculateChanges: Boolean = false,
    val position: Int = 0,
    val ids: List<String>,
    val total: Int? = null,
)

internal data object EmailSubmissionQueryMethod :
    JmapMethod<EmailSubmissionQueryArgs, EmailSubmissionQueryResponse> {
    override val name: String = "EmailSubmission/query"
    override val capability: String = JmapCapabilities.SUBMISSION
    override val argumentsSerializer = EmailSubmissionQueryArgs.serializer()
    override val responseSerializer = EmailSubmissionQueryResponse.serializer()
}

@Serializable
internal data class EmailSubmissionGetArgs(
    val accountId: String,
    val ids: List<String>,
    val properties: List<String>,
)

@Serializable
internal data class EmailSubmissionDto(
    val id: String,
    val emailId: String,
    val identityId: String,
    val threadId: String? = null,
    val sendAt: String? = null,
    val undoStatus: String? = null,
)

@Serializable
internal data class EmailSubmissionGetResponse(
    val accountId: String = "",
    val state: String = "",
    val list: List<EmailSubmissionDto>,
    val notFound: List<String> = emptyList(),
)

internal data object EmailSubmissionGetMethod :
    JmapMethod<EmailSubmissionGetArgs, EmailSubmissionGetResponse> {
    override val name: String = "EmailSubmission/get"
    override val capability: String = JmapCapabilities.SUBMISSION
    override val argumentsSerializer = EmailSubmissionGetArgs.serializer()
    override val responseSerializer = EmailSubmissionGetResponse.serializer()
}

@Serializable
internal data class ScheduledEmailDetailDto(
    val id: String,
    val threadId: String? = null,
    val subject: String? = null,
    val to: List<EmailAddressDto> = emptyList(),
    val from: List<EmailAddressDto> = emptyList(),
    val preview: String? = null,
)

@Serializable
internal data class ScheduledEmailGetResponse(
    val accountId: String = "",
    val state: String = "",
    val list: List<ScheduledEmailDetailDto>,
    val notFound: List<String> = emptyList(),
)

internal data object ScheduledEmailGetMethod :
    JmapMethod<EmailGetArgs, ScheduledEmailGetResponse> {
    override val name: String = "Email/get"
    override val capability: String = JmapCapabilities.MAIL
    override val argumentsSerializer = EmailGetArgs.serializer()
    override val responseSerializer = ScheduledEmailGetResponse.serializer()
}
