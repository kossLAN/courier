package dev.kosslan.mail.lib.vcard

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

internal fun MutableMap<String, JsonElement>.addMedia(property: VCardProperty) {
    val kind = property.name.lowercase().let { if (it == "photo") "photo" else it }
    val encoding = property.params["ENCODING"].orEmpty()
    val type = property.params["MEDIATYPE"] ?: property.params["TYPE"]
    val uri =
        if (encoding.equals("B", true) || encoding.equals("BASE64", true)) {
            val mime = type?.takeIf { '/' in it } ?: "image/${type?.lowercase() ?: "jpeg"}"
            "data:$mime;base64,${property.rawValue}"
        } else {
            property.value
        }
    if (uri.startsWith("data:") || uri.startsWith("http://") || uri.startsWith("https://")) {
        addCollectionValue(
            "media",
            "m",
            jsonObject("kind" to kind, "uri" to uri, "mediaType" to type),
        )
    }
}

internal fun MutableMap<String, JsonElement>.addCryptoKey(property: VCardProperty) {
    addCollectionValue(
        "cryptoKeys",
        "k",
        jsonObject(
            "uri" to property.value,
            "mediaType" to property.params["MEDIATYPE"],
            "contexts" to property.params.contexts().takeIf(Map<String, Boolean>::isNotEmpty),
        ),
    )
}

internal fun MutableMap<String, JsonElement>.addRelated(property: VCardProperty) {
    val related = (get("relatedTo") as? JsonObject)?.toMutableMap() ?: linkedMapOf()
    val relations =
        property.params["TYPE"]?.split(',')?.associate { it.trim().lowercase() to true }.orEmpty()
    related[property.value] =
        jsonObject("relation" to relations.takeIf(Map<String, Boolean>::isNotEmpty))
    put("relatedTo", JsonObject(related))
}

internal fun MutableMap<String, JsonElement>.addLanguage(property: VCardProperty) {
    addCollectionValue(
        "preferredLanguages",
        "l",
        jsonObject(
            "language" to property.value,
            "contexts" to property.params.contexts().takeIf(Map<String, Boolean>::isNotEmpty),
            "pref" to property.params.preference(),
        ),
    )
}

internal fun MutableMap<String, JsonElement>.addGender(property: VCardProperty) {
    val current = (get("speakToAs") as? JsonObject)?.toMutableMap() ?: linkedMapOf()
    when (property.name) {
        "GRAMGENDER" -> current["grammaticalGender"] = stringElement(property.value.lowercase())
        "GENDER" -> current.addGenderValue(property)
        "PRONOUNS" -> current.addPronouns(property.value, property)
    }
    put("speakToAs", JsonObject(current))
}

private fun MutableMap<String, JsonElement>.addGenderValue(property: VCardProperty) {
    val (sex, identity) = property.value.split(';', limit = 2).let {
        it.firstOrNull().orEmpty() to it.getOrNull(1)
    }
    val mapped =
        mapOf(
            "M" to "masculine",
            "F" to "feminine",
            "O" to "other",
            "N" to "none",
            "U" to "unknown",
        )[sex.uppercase()]
    mapped?.let { this["grammaticalGender"] = stringElement(it) }
    identity?.let { addPronouns(it, property) }
}

internal fun MutableMap<String, JsonElement>.addPronouns(value: String, property: VCardProperty) {
    val pronouns = (get("pronouns") as? JsonObject)?.toMutableMap() ?: linkedMapOf()
    pronouns["p${pronouns.size}"] =
        jsonObject(
            "pronouns" to value,
            "pref" to property.params.preference(),
            "contexts" to property.params.contexts().takeIf(Map<String, Boolean>::isNotEmpty),
        )
    put("pronouns", JsonObject(pronouns))
}

internal fun MutableMap<String, JsonElement>.addAddressMetadata(property: VCardProperty) {
    val addresses = (get("addresses") as? JsonObject)?.toMutableMap() ?: linkedMapOf()
    val key = addresses.keys.lastOrNull() ?: "a0"
    val address = (addresses[key] as? JsonObject)?.toMutableMap() ?: linkedMapOf()
    val field = mapOf("GEO" to "coordinates", "TZ" to "timeZone", "LABEL" to "fullAddress")
    address[field.getValue(property.name)] = stringElement(property.value)
    addresses[key] = JsonObject(address)
    put("addresses", JsonObject(addresses))
}

internal fun MutableMap<String, JsonElement>.attachPlace(kind: String, place: String?) {
    if (place == null) return
    val anniversaries = (get("anniversaries") as? JsonObject)?.toMutableMap() ?: linkedMapOf()
    val key =
        anniversaries.entries
            .firstOrNull { (_, value) -> (value as? JsonObject)?.string("kind") == kind }
            ?.key ?: "a${anniversaries.size}"
    val anniversary = (anniversaries[key] as? JsonObject)?.toMutableMap() ?: linkedMapOf()
    anniversary.putIfAbsent("kind", stringElement(kind))
    anniversary.putIfAbsent("date", stringElement(""))
    anniversary["place"] = jsonObject("fullAddress" to place)
    anniversaries[key] = JsonObject(anniversary)
    put("anniversaries", JsonObject(anniversaries))
}
