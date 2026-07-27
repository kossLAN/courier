package dev.kosslan.mail.lib.vcard

import java.util.UUID
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * Parses vCard 2.1, 3.0, or 4.0 text into opaque RFC 9553 JSContact objects.
 *
 * Only JSContact fields with an understood vCard mapping are materialized;
 * unknown extension properties are ignored.
 */
public fun parseVCard(value: String): List<JsonObject> {
    val contacts = mutableListOf<JsonObject>()
    var properties: MutableList<VCardProperty>? = null
    normalizedLines(value).forEach { rawLine ->
        val line = rawLine.trim()
        when {
            line.equals("BEGIN:VCARD", ignoreCase = true) -> properties = mutableListOf()

            line.equals("END:VCARD", ignoreCase = true) -> {
                properties?.let(::buildContact)?.let(contacts::add)
                properties = null
            }

            line.isNotEmpty() -> parseProperty(line)?.let { properties?.add(it) }
        }
    }
    return contacts
}

@Suppress("CyclomaticComplexMethod") // Direct property dispatch mirrors the vCard grammar.
private fun buildContact(properties: List<VCardProperty>): JsonObject? {
    val card = linkedMapOf<String, JsonElement>()
    card["id"] = jsonObject("value" to "import-${UUID.randomUUID()}").getValue("value")
    card["addressBookIds"] = JsonObject(emptyMap())
    var birthPlace: String? = null
    var deathPlace: String? = null
    properties.forEach { property ->
        when (property.name) {
            "FN" -> if ("name" !in card) card["name"] = formattedName(property.value)

            "N" -> structuredName(property.value)?.let { card["name"] = it }

            "EMAIL" -> card.addEmail(property)

            "TEL" -> card.addPhone(property)

            "ORG" -> card.addOrganization(property)

            "ADR" -> card.addAddress(property)

            "NOTE" -> card.addCollectionValue("notes", "n", jsonObject("note" to property.value))

            "NICKNAME" ->
                card.addCollectionValue("nicknames", "n", jsonObject("name" to property.value))

            "UID" -> card["uid"] = stringElement(property.value)

            "KIND" -> card.addKind(property.value)

            "MEMBER" -> card.addMember(property.value)

            "TITLE", "ROLE" -> card.addTitle(property)

            "URL", "IMPP", "SOCIALPROFILE", "X-SOCIALPROFILE" ->
                card.addOnlineService(property)

            "BDAY" -> card.addAnniversary("birth", property.value)

            "ANNIVERSARY", "X-ANNIVERSARY" -> card.addAnniversary("wedding", property.value)

            "DEATHDATE", "X-DEATHDATE" -> card.addAnniversary("death", property.value)

            "BIRTHPLACE" -> birthPlace = property.value

            "DEATHPLACE" -> deathPlace = property.value

            "CATEGORIES" -> card.addCategories(property.value)

            "PHOTO", "LOGO", "SOUND" -> card.addMedia(property)

            "KEY" -> card.addCryptoKey(property)

            "RELATED" -> card.addRelated(property)

            "LANG" -> card.addLanguage(property)

            "PRODID" -> card["prodId"] = stringElement(property.value)

            "REV" -> card["updated"] = stringElement(property.value)

            "CREATED" -> card["created"] = stringElement(property.value)

            "CALURI" -> card["calendarUri"] = stringElement(property.value)

            "CALADRURI" -> card["schedulingUri"] = stringElement(property.value)

            "FBURL" -> card["freeBusyUri"] = stringElement(property.value)

            "SOURCE" -> card["source"] = stringElement(property.value)

            "GENDER", "GRAMGENDER", "PRONOUNS" -> card.addGender(property)

            "GEO", "TZ", "LABEL" -> card.addAddressMetadata(property)
        }
    }
    card.attachPlace("birth", birthPlace)
    card.attachPlace("death", deathPlace)
    val contact = JsonObject(card)
    val hasName =
        contact.objectValue("name")?.arrayValues("components")?.isNotEmpty() == true ||
            !contact.objectValue("name")?.string("full").isNullOrEmpty()
    val hasEmail = contact.objectValues("emails").isNotEmpty()
    return contact.takeIf { hasName || hasEmail || contact.string("kind") == "group" }
}

private fun formattedName(value: String): JsonObject {
    val parts = value.split(' ').filter(String::isNotBlank)
    val components =
        when {
            parts.size >= 2 ->
                listOf(
                    jsonObject("kind" to "given", "value" to parts.first()),
                    jsonObject("kind" to "surname", "value" to parts.drop(1).joinToString(" ")),
                )

            parts.size == 1 -> listOf(jsonObject("kind" to "given", "value" to parts.first()))

            else -> emptyList()
        }
    return jsonObject("full" to value, "components" to components, "isOrdered" to true)
}

private fun structuredName(value: String): JsonObject? {
    val parts = splitQuoted(value, ';').map(::decodeVCardValue)
    val components =
        listOf(
            "title" to parts.getOrNull(NAME_PREFIX_INDEX),
            "given" to parts.getOrNull(1),
            "given2" to parts.getOrNull(2),
            "surname" to parts.getOrNull(0),
            "generation" to parts.getOrNull(NAME_SUFFIX_INDEX),
        ).mapNotNull { (kind, part) ->
            part?.takeIf(String::isNotEmpty)?.let { jsonObject("kind" to kind, "value" to it) }
        }
    return components.takeIf(List<JsonObject>::isNotEmpty)?.let {
        jsonObject("components" to it, "isOrdered" to true)
    }
}

private const val NAME_PREFIX_INDEX = 3
private const val NAME_SUFFIX_INDEX = 4
