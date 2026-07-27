package dev.kosslan.mail.core.database

import androidx.room.Entity
import androidx.room.Index

@Entity(tableName = "mailboxes", primaryKeys = ["id"])
internal data class MailboxEntity(
    val id: String,
    val name: String,
    val parentId: String?,
    val role: String?,
    val sortOrder: Int,
    val totalEmails: Int,
    val unreadEmails: Int,
    val totalThreads: Int,
    val unreadThreads: Int,
    val mayReadItems: Boolean,
    val mayAddItems: Boolean,
    val mayRemoveItems: Boolean,
    val maySetSeen: Boolean,
    val maySetKeywords: Boolean,
    val mayCreateChild: Boolean,
    val mayRename: Boolean,
    val mayDelete: Boolean,
    val maySubmit: Boolean,
    val isSubscribed: Boolean,
)

@Entity(
    tableName = "emails",
    primaryKeys = ["id"],
    indices = [
        Index(value = ["threadId"]),
        Index(value = ["receivedAtEpochMillis"]),
    ],
)
internal data class EmailEntity(
    val id: String,
    val threadId: String,
    val mailboxIdsJson: String,
    val keywordsJson: String,
    val size: Long,
    val receivedAtEpochMillis: Long,
    val senderName: String?,
    val senderEmail: String?,
    val recipientsJson: String,
    val subject: String?,
    val preview: String?,
    val hasAttachment: Boolean,
)

@Entity(
    tableName = "email_query_pages",
    primaryKeys = ["mailboxId", "emailId"],
    indices = [
        Index(value = ["emailId"]),
        Index(value = ["mailboxId", "ordinal"], unique = true),
    ],
)
internal data class EmailQueryPageEntity(
    val mailboxId: String,
    val emailId: String,
    val ordinal: Int,
    val queryState: String,
    val total: Int,
)

@Entity(tableName = "email_query_states", primaryKeys = ["mailboxId"])
internal data class EmailQueryStateEntity(
    val mailboxId: String,
    val queryState: String,
    val total: Int,
)

@Entity(tableName = "email_bodies", primaryKeys = ["emailId"])
internal data class EmailBodyEntity(
    val emailId: String,
    val payloadJson: String,
    val sanitizedHtml: String?,
    val plainText: String?,
    val cachedAtEpochMillis: Long,
    val lastAccessedAtEpochMillis: Long,
)

@Entity(tableName = "threads", primaryKeys = ["id"])
internal data class ThreadEntity(val id: String, val emailIdsJson: String)

@Entity(tableName = "sync_state", primaryKeys = ["collection"])
internal data class SyncStateEntity(val collection: String, val state: String)

@Entity(
    tableName = "outbox_ops",
    primaryKeys = ["id"],
    indices = [
        Index(value = ["emailId"]),
        Index(value = ["createdAtEpochMillis"]),
    ],
)
internal data class OutboxOperationEntity(
    val id: String,
    val emailId: String,
    val kind: String,
    val valuesJson: String,
    val createdAtEpochMillis: Long,
    val attempts: Int,
    val lastError: String?,
)
