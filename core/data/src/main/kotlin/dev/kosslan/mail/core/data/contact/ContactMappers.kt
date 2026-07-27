package dev.kosslan.mail.core.data.contact

import dev.kosslan.mail.core.database.StoredAddressBook
import dev.kosslan.mail.core.database.StoredContactCard
import dev.kosslan.mail.core.jmap.AddressBookDto
import dev.kosslan.mail.core.model.AddressBook
import dev.kosslan.mail.core.model.AddressBookKey
import dev.kosslan.mail.core.model.Contact
import dev.kosslan.mail.core.model.ContactEmail
import dev.kosslan.mail.core.model.ContactKey
import dev.kosslan.mail.core.model.ContactPhone
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

internal fun JsonObject.toStoredContact(accountId: String): StoredContactCard {
    val id = string("id") ?: error("ContactCard/get omitted id")
    val displayName = contactDisplayName()
    val surname = nameComponent("surname")
    val given = nameComponent("given")
    val sortName = listOf(surname, given).filter(String::isNotBlank).joinToString(" ")
    return StoredContactCard(
        accountId = accountId,
        id = id,
        addressBookIds = trueKeys("addressBookIds"),
        displayName = displayName,
        sortName = sortName.ifBlank { displayName },
        payloadJson = toString(),
    )
}

internal fun StoredContactCard.toDomainContact(): Contact {
    val payload = Json.parseToJsonElement(payloadJson).jsonObject
    return Contact(
        key = ContactKey(accountId, id),
        uid = payload.string("uid"),
        kind = payload.string("kind").toContactKind(),
        displayName = displayName,
        givenName = payload.nameComponent("given"),
        surname = payload.nameComponent("surname"),
        emails =
            payload.objectEntries("emails").map { (entryId, email) ->
                ContactEmail(
                    id = entryId,
                    address = email.string("address").orEmpty(),
                    label = email.string("label"),
                    isWork = email.objectValue("contexts")?.boolean("work") == true,
                    isPrivate = email.objectValue("contexts")?.boolean("private") == true,
                    preference = email.int("pref"),
                )
            },
        phones =
            payload.objectEntries("phones").map { (entryId, phone) ->
                ContactPhone(
                    id = entryId,
                    number = phone.string("number").orEmpty(),
                    label = phone.string("label"),
                    features = phone.trueKeys("features"),
                    isWork = phone.objectValue("contexts")?.boolean("work") == true,
                    isPrivate = phone.objectValue("contexts")?.boolean("private") == true,
                    preference = phone.int("pref"),
                )
            },
        organization = payload.objectValues("organizations").firstOrNull()?.string("name"),
        title = payload.objectValues("titles").firstOrNull()?.string("name"),
        notes = payload.objectValues("notes").firstOrNull()?.string("note"),
        addressBookIds = addressBookIds,
        keywords = payload.trueKeys("keywords"),
        memberIds = payload.trueKeys("members").map(::normalizeMemberId).toSet(),
    )
}

internal fun AddressBookDto.toStored(accountId: String): StoredAddressBook = StoredAddressBook(
    accountId = accountId,
    id = id,
    name = name,
    description = description,
    isDefault = isDefault,
    isSubscribed = isSubscribed,
    sortOrder = sortOrder,
    myRightsJson = myRights?.toString() ?: "{}",
)

internal fun StoredAddressBook.toDomain(): AddressBook {
    val rights = Json.parseToJsonElement(myRightsJson).jsonObject
    return AddressBook(
        key = AddressBookKey(accountId, id),
        name = name,
        description = description,
        isDefault = isDefault,
        isSubscribed = isSubscribed,
        sortOrder = sortOrder,
        mayWrite = rights["mayWrite"]?.jsonPrimitive?.booleanOrNull ?: true,
    )
}
