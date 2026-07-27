package dev.kosslan.mail.core.jmap

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Wire representation of RFC 8621 mailbox rights. */
@Serializable
public data class MailboxRightsDto(
    public val mayReadItems: Boolean = false,
    public val mayAddItems: Boolean = false,
    public val mayRemoveItems: Boolean = false,
    public val maySetSeen: Boolean = false,
    public val maySetKeywords: Boolean = false,
    public val mayCreateChild: Boolean = false,
    public val mayRename: Boolean = false,
    public val mayDelete: Boolean = false,
    public val maySubmit: Boolean = false,
)

/** Wire representation of an RFC 8621 Mailbox object. */
@Serializable
public data class MailboxDto(
    public val id: String,
    public val name: String,
    public val parentId: String? = null,
    public val role: String? = null,
    public val sortOrder: Int = 0,
    public val totalEmails: Int = 0,
    public val unreadEmails: Int = 0,
    public val totalThreads: Int = 0,
    public val unreadThreads: Int = 0,
    public val myRights: MailboxRightsDto = MailboxRightsDto(),
    public val isSubscribed: Boolean = true,
)

/** Wire representation of an RFC 8621 email address. */
@Serializable
public data class EmailAddressDto(public val name: String? = null, public val email: String)

/** Wire representation of one MIME body part returned by Email/get. */
@Serializable
public data class EmailBodyPartDto(
    public val partId: String? = null,
    public val blobId: String? = null,
    public val type: String? = null,
    public val name: String? = null,
    public val disposition: String? = null,
    public val size: Long? = null,
    public val cid: String? = null,
    public val subParts: List<EmailBodyPartDto> = emptyList(),
)

/** Wire representation of an Email/get body value. */
@Serializable
public data class EmailBodyValueDto(
    public val value: String,
    public val isEncodingProblem: Boolean = false,
    public val isTruncated: Boolean = false,
)

/** Wire representation of an attachment exposed by Email/get. */
@Serializable
public data class EmailAttachmentDto(
    public val blobId: String,
    public val type: String,
    public val name: String? = null,
    public val size: Long? = null,
    public val disposition: String? = null,
    public val cid: String? = null,
)

/** Wire representation shared by list and full Email/get responses. */
@Serializable
public data class EmailDto(
    public val id: String,
    public val threadId: String,
    public val mailboxIds: Map<String, Boolean>,
    public val keywords: Map<String, Boolean>,
    public val size: Long,
    public val receivedAt: String,
    public val sentAt: String? = null,
    public val from: List<EmailAddressDto>? = null,
    public val to: List<EmailAddressDto>? = null,
    public val cc: List<EmailAddressDto>? = null,
    public val bcc: List<EmailAddressDto>? = null,
    public val replyTo: List<EmailAddressDto>? = null,
    public val subject: String? = null,
    public val preview: String? = null,
    public val hasAttachment: Boolean = false,
    public val textBody: List<EmailBodyPartDto> = emptyList(),
    public val htmlBody: List<EmailBodyPartDto> = emptyList(),
    public val bodyValues: Map<String, EmailBodyValueDto> = emptyMap(),
    public val attachments: List<EmailAttachmentDto> = emptyList(),
    public val blobId: String? = null,
    public val bodyStructure: EmailBodyPartDto? = null,
    /** RFC 8621 parsed form: message ids with their angle brackets removed. */
    public val messageId: List<String>? = null,
    /** RFC 8621 parsed form: message ids with their angle brackets removed. */
    public val references: List<String>? = null,
)

/** Wire representation of an RFC 8621 Thread object. */
@Serializable
public data class ThreadDto(public val id: String, public val emailIds: List<String>)
