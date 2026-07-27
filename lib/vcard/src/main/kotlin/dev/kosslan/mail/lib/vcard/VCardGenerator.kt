package dev.kosslan.mail.lib.vcard

import kotlinx.serialization.json.JsonObject

/** Generates canonical CRLF-delimited vCard 3.0 text for [contacts]. */
public fun generateVCard(contacts: List<JsonObject>): String =
    contacts.joinToString("\r\n", transform = ::generateSingleVCard)

/** Generates one vCard block for [contact]. */
public fun contactToVCard(contact: JsonObject): String = generateSingleVCard(contact)

/** Generates consecutive vCard blocks for [contacts]. */
public fun contactsToVCard(contacts: List<JsonObject>): String = generateVCard(contacts)

private fun generateSingleVCard(contact: JsonObject): String = buildList {
    add("BEGIN:VCARD")
    add("VERSION:3.0")
    addIdentityProperties(contact)
    addCommunicationProperties(contact)
    addRelationshipProperties(contact)
    addMediaProperties(contact)
    addCalendarProperties(contact)
    add("END:VCARD")
}.joinToString("\r\n")

private fun MutableList<String>.addIdentityProperties(contact: JsonObject) {
    contact.string("uid")?.let { add("UID:$it") }
    contact.string("prodId")?.let { add("PRODID:$it") }
    contact.string("kind")?.let { add("KIND:$it") }
    contact.string("updated")?.let { add("REV:$it") }
    addName(contact)
    contact.objectValues("nicknames").forEach { nickname ->
        nickname.string("name")?.let { add("NICKNAME:${encodeVCardValue(it)}") }
    }
    contact.objectValues("organizations").forEach { addOrganization(it) }
    contact.objectValues("titles").forEach { addTitle(it) }
}

private fun MutableList<String>.addCommunicationProperties(contact: JsonObject) {
    contact.objectValues("emails").forEach { addEmail(it) }
    contact.objectValues("phones").forEach { addPhone(it) }
    contact.objectValues("addresses").forEach { addAddress(it) }
    contact.objectValues("onlineServices").forEach { addOnlineService(it) }
    contact.objectValues("preferredLanguages").forEach { addLanguage(it) }
}

private fun MutableList<String>.addRelationshipProperties(contact: JsonObject) {
    contact.objectValues("anniversaries").forEach { addAnniversary(it) }
    contact.trueKeys("keywords").takeIf(List<String>::isNotEmpty)?.let {
        add("CATEGORIES:${it.joinToString(",") { value -> encodeVCardValue(value) }}")
    }
    addRelated(contact)
    contact.objectValues("cryptoKeys").forEach { addCryptoKey(it) }
    contact.objectValues("notes").forEach { note ->
        note.string("note")?.takeIf(String::isNotEmpty)?.let {
            add("NOTE:${encodeVCardValue(it)}")
        }
    }
    contact.trueKeys("members").forEach { add("MEMBER:urn:uuid:$it") }
}

private fun MutableList<String>.addMediaProperties(contact: JsonObject) {
    contact.objectValues("media").forEach { addMedia(it) }
    contact.objectValues("addresses").forEach {
        it.string("coordinates")?.let { value -> add("GEO:$value") }
        it.string("timeZone")?.let { value -> add("TZ:$value") }
    }
    addGender(contact)
}

private fun MutableList<String>.addCalendarProperties(contact: JsonObject) {
    contact.string("calendarUri")?.let { add("CALURI:$it") }
    contact.string("schedulingUri")?.let { add("CALADRURI:$it") }
    contact.string("freeBusyUri")?.let { add("FBURL:$it") }
    contact.string("source")?.let { add("SOURCE:$it") }
    contact.string("created")?.let { add("CREATED:$it") }
}
