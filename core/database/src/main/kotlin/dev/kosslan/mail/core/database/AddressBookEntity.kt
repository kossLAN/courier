package dev.kosslan.mail.core.database

import androidx.room.Entity
import androidx.room.Index

@Entity(
    tableName = "address_books",
    primaryKeys = ["accountId", "id"],
    indices = [Index(value = ["accountId"])],
)
internal data class AddressBookEntity(
    val accountId: String,
    val id: String,
    val name: String,
    val description: String?,
    val isDefault: Boolean,
    val isSubscribed: Boolean,
    val sortOrder: Int,
    val myRightsJson: String,
)

internal fun StoredAddressBook.toEntity(): AddressBookEntity = AddressBookEntity(
    accountId = accountId,
    id = id,
    name = name,
    description = description,
    isDefault = isDefault,
    isSubscribed = isSubscribed,
    sortOrder = sortOrder,
    myRightsJson = myRightsJson,
)

internal fun AddressBookEntity.toStored(): StoredAddressBook = StoredAddressBook(
    accountId = accountId,
    id = id,
    name = name,
    description = description,
    isDefault = isDefault,
    isSubscribed = isSubscribed,
    sortOrder = sortOrder,
    myRightsJson = myRightsJson,
)
