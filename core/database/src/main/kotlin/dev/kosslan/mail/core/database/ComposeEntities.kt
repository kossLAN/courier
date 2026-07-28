package dev.kosslan.mail.core.database

import androidx.room.Entity
import androidx.room.Index

@Entity(
    tableName = "drafts",
    primaryKeys = ["id"],
    indices = [
        Index(value = ["updatedAtEpochMillis"]),
        Index(value = ["pendingSendAtEpochMillis"]),
    ],
)
internal data class DraftEntity(
    val id: String,
    val composeMode: String,
    val bodyFormat: String,
    val identityId: String?,
    val fromJson: String?,
    val toJson: String,
    val ccJson: String,
    val bccJson: String,
    val subject: String,
    val htmlBody: String?,
    val textBody: String,
    val attachmentsJson: String,
    val inReplyTo: String?,
    val referenceHeader: String?,
    val sourceEmailId: String?,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
    val pendingSendAtEpochMillis: Long?,
)

@Entity(
    tableName = "identities",
    primaryKeys = ["id"],
    indices = [Index(value = ["email"])],
)
internal data class IdentityEntity(
    val id: String,
    val name: String,
    val email: String,
    val replyToJson: String,
    val bccJson: String,
    val textSignature: String?,
    val htmlSignature: String?,
    val mayDelete: Boolean,
)

@Entity(
    tableName = "email_templates",
    primaryKeys = ["id"],
    indices = [Index(value = ["name"])],
)
internal data class EmailTemplateEntity(
    val id: String,
    val name: String,
    val subject: String,
    val body: String,
    val category: String,
    val isFavorite: Boolean,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
)
