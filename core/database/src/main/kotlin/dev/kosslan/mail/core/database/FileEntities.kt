package dev.kosslan.mail.core.database

import androidx.room.Entity
import androidx.room.Index

@Entity(
    tableName = "file_nodes",
    primaryKeys = ["accountId", "id"],
    indices = [
        Index(value = ["accountId"]),
        Index(value = ["accountId", "parentId"]),
        Index(value = ["name"]),
    ],
)
internal data class FileNodeEntity(
    val accountId: String,
    val id: String,
    val parentId: String?,
    val name: String,
    val type: String,
    val blobId: String?,
    val size: Long?,
    val created: String?,
    val updated: String?,
    val myRightsJson: String,
    val shareWithJson: String,
    val isShared: Boolean,
    val accountName: String?,
)

@Entity(
    tableName = "file_quotas",
    primaryKeys = ["accountId", "id"],
    indices = [Index(value = ["accountId"])],
)
internal data class FileQuotaEntity(
    val accountId: String,
    val id: String,
    val resourceType: String,
    val used: Long,
    val hardLimit: Long?,
    val scope: String?,
    val name: String?,
    val description: String?,
)
