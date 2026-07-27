package dev.kosslan.mail.core.database

import org.json.JSONArray

internal fun StoredContactCard.toEntity(): ContactCardEntity = ContactCardEntity(
    accountId = accountId,
    id = id,
    addressBookIdsJson = JSONArray(addressBookIds.toList()).toString(),
    displayName = displayName,
    sortName = sortName,
    payloadJson = payloadJson,
)

internal fun ContactCardEntity.toStored(): StoredContactCard = StoredContactCard(
    accountId = accountId,
    id = id,
    addressBookIds = addressBookIdsJson.toStringSet(),
    displayName = displayName,
    sortName = sortName,
    payloadJson = payloadJson,
)

private fun String.toStringSet(): Set<String> {
    val array = JSONArray(this)
    return buildSet {
        repeat(array.length()) { index -> add(array.getString(index)) }
    }
}
