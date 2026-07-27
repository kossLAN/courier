package dev.kosslan.mail.core.database

import androidx.room.Entity
import androidx.room.Index

@Entity(
    tableName = "contact_cards",
    primaryKeys = ["accountId", "id"],
    indices = [
        Index(value = ["accountId"]),
        Index(value = ["sortName"]),
    ],
)
internal data class ContactCardEntity(
    val accountId: String,
    val id: String,
    val addressBookIdsJson: String,
    val displayName: String,
    val sortName: String,
    val payloadJson: String,
)
