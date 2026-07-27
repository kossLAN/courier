package dev.kosslan.mail.lib.vcard

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

internal fun MutableMap<String, JsonElement>.addEmail(property: VCardProperty) {
    addCollectionValue(
        "emails",
        "e",
        jsonObject(
            "address" to stripScheme(property.value, "mailto"),
            "contexts" to property.params.contexts().takeIf(Map<String, Boolean>::isNotEmpty),
            "label" to property.params["X-ABLABEL"],
            "pref" to property.params.preference(),
        ),
    )
}

internal fun MutableMap<String, JsonElement>.addPhone(property: VCardProperty) {
    val phoneFeatures = setOf("CELL", "FAX", "VOICE", "PAGER", "VIDEO", "TEXT", "TEXTPHONE")
    val features =
        property.params["TYPE"]
            ?.uppercase()
            ?.split(',')
            ?.filter(phoneFeatures::contains)
            ?.associate { it.lowercase() to true }
            .orEmpty()
    addCollectionValue(
        "phones",
        "p",
        jsonObject(
            "number" to stripScheme(property.value, "tel"),
            "contexts" to property.params.contexts().takeIf(Map<String, Boolean>::isNotEmpty),
            "features" to features.takeIf(Map<String, Boolean>::isNotEmpty),
            "label" to property.params["X-ABLABEL"],
            "pref" to property.params.preference(),
        ),
    )
}

internal fun MutableMap<String, JsonElement>.addOrganization(property: VCardProperty) {
    val parts = splitQuoted(property.value, ';').map(::decodeVCardValue).filter(String::isNotEmpty)
    if (parts.isEmpty()) return
    addCollectionValue(
        "organizations",
        "o",
        jsonObject(
            "name" to parts.first(),
            "units" to parts.drop(1).map { jsonObject("name" to it) },
        ),
    )
}

internal fun MutableMap<String, JsonElement>.addAddress(property: VCardProperty) {
    val parts = splitQuoted(property.value, ';').map(::decodeVCardValue)
    addCollectionValue(
        "addresses",
        "a",
        jsonObject(
            "street" to parts.getOrNull(ADDRESS_STREET_INDEX)?.takeIf(String::isNotEmpty),
            "locality" to parts.getOrNull(ADDRESS_LOCALITY_INDEX)?.takeIf(String::isNotEmpty),
            "region" to parts.getOrNull(ADDRESS_REGION_INDEX)?.takeIf(String::isNotEmpty),
            "postcode" to parts.getOrNull(ADDRESS_POSTCODE_INDEX)?.takeIf(String::isNotEmpty),
            "country" to parts.getOrNull(ADDRESS_COUNTRY_INDEX)?.takeIf(String::isNotEmpty),
            "countryCode" to property.params["CC"],
            "fullAddress" to property.params["LABEL"],
            "coordinates" to property.params["GEO"]?.let { stripScheme(it, "geo") },
            "timeZone" to property.params["TZ"],
            "contexts" to property.params.contexts().takeIf(Map<String, Boolean>::isNotEmpty),
            "pref" to property.params.preference(),
        ),
    )
}

internal fun MutableMap<String, JsonElement>.addKind(value: String) {
    val allowed = setOf("group", "individual", "org", "location", "device", "application")
    value.lowercase().takeIf(allowed::contains)?.let { put("kind", stringElement(it)) }
}

internal fun MutableMap<String, JsonElement>.addMember(value: String) {
    val members = (get("members") as? JsonObject)?.toMutableMap() ?: linkedMapOf()
    members[value.removePrefix("urn:uuid:")] = booleanElement(true)
    put("members", JsonObject(members))
}

internal fun MutableMap<String, JsonElement>.addTitle(property: VCardProperty) {
    addCollectionValue(
        "titles",
        "t",
        jsonObject("name" to property.value, "kind" to property.name.lowercase()),
    )
}

internal fun MutableMap<String, JsonElement>.addOnlineService(property: VCardProperty) {
    val isUrl = property.name == "URL"
    addCollectionValue(
        "onlineServices",
        "u",
        jsonObject(
            "uri" to property.value,
            "service" to (property.params["X-SERVICE-TYPE"] ?: property.params["SERVICE"]),
            "user" to property.params["X-USER"],
            "label" to property.params["X-ABLABEL"],
            "contexts" to property.params.contexts().takeIf(Map<String, Boolean>::isNotEmpty),
            "pref" to property.params.preference(),
            "kind" to if (isUrl) "uri" else null,
        ),
    )
}

internal fun MutableMap<String, JsonElement>.addAnniversary(kind: String, date: String) {
    addCollectionValue("anniversaries", "a", jsonObject("kind" to kind, "date" to date))
}

internal fun MutableMap<String, JsonElement>.addCategories(value: String) {
    val keywords = (get("keywords") as? JsonObject)?.toMutableMap() ?: linkedMapOf()
    splitQuoted(value, ',').map(::decodeVCardValue).map(String::trim).filter(String::isNotEmpty)
        .forEach { keywords[it] = booleanElement(true) }
    put("keywords", JsonObject(keywords))
}

private const val ADDRESS_STREET_INDEX = 2
private const val ADDRESS_LOCALITY_INDEX = 3
private const val ADDRESS_REGION_INDEX = 4
private const val ADDRESS_POSTCODE_INDEX = 5
private const val ADDRESS_COUNTRY_INDEX = 6
