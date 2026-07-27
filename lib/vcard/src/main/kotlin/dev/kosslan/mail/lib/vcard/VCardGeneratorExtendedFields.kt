package dev.kosslan.mail.lib.vcard

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal fun MutableList<String>.addAnniversary(anniversary: JsonObject) {
    val date = anniversaryDate(anniversary["date"])
    val place = anniversary.objectValue("place")?.string("fullAddress")
    when (anniversary.string("kind")) {
        "birth" -> {
            if (date.isNotEmpty()) add("BDAY:$date")
            place?.let { add("BIRTHPLACE:${encodeVCardValue(it)}") }
        }

        "wedding" -> if (date.isNotEmpty()) add("ANNIVERSARY:$date")

        "death" -> {
            if (date.isNotEmpty()) add("DEATHDATE:$date")
            place?.let { add("DEATHPLACE:${encodeVCardValue(it)}") }
        }
    }
}

private fun anniversaryDate(element: JsonElement?): String {
    val primitive = element as? JsonPrimitive
    val value = element as? JsonObject
    val utc = value?.string("utc")
    val year = value?.int("year")?.toString()?.padStart(YEAR_WIDTH, '0')
    val month = value?.int("month")?.toString()?.padStart(DATE_PART_WIDTH, '0')
    val day = value?.int("day")?.toString()?.padStart(DATE_PART_WIDTH, '0')
    return when {
        primitive != null -> primitive.content
        utc != null -> utc.substringBefore('T')
        year != null && month != null && day != null -> "$year-$month-$day"
        month != null && day != null -> "--$month-$day"
        year != null && month != null -> "$year-$month"
        year != null -> year
        else -> ""
    }
}

internal fun MutableList<String>.addOnlineService(service: JsonObject) {
    val uri = service.string("uri")?.takeIf(String::isNotEmpty) ?: return
    val isImpp = service.string("service") != null || service.string("user") != null
    val extras =
        listOfNotNull(
            service.string("service")?.let { "X-SERVICE-TYPE=$it" },
            contextType(service.objectValue("contexts"))?.let { "TYPE=$it" },
            service.int("pref")?.let { "PREF=$it" },
        )
    val params = extras.joinToString(";", prefix = if (extras.isEmpty()) "" else ";")
    add("${if (isImpp) "IMPP" else "URL"}$params:$uri")
}

internal fun MutableList<String>.addLanguage(language: JsonObject) {
    val value = language.string("language") ?: return
    val params =
        propertyParams(contextType(language.objectValue("contexts")), language.int("pref"))
    add("LANG$params:$value")
}

internal fun MutableList<String>.addRelated(contact: JsonObject) {
    contact.objectValue("relatedTo")?.forEach { (uri, element) ->
        val relation = (element as? JsonObject)?.trueKeys("relation")?.firstOrNull()
        add("RELATED${relation?.let { ";TYPE=$it" }.orEmpty()}:$uri")
    }
}

internal fun MutableList<String>.addCryptoKey(key: JsonObject) {
    val uri = key.string("uri") ?: return
    val extras =
        listOfNotNull(
            contextType(key.objectValue("contexts"))?.let { "TYPE=$it" },
            key.string("mediaType")?.let { "MEDIATYPE=$it" },
        )
    val params = extras.joinToString(";", prefix = if (extras.isEmpty()) "" else ";")
    add("KEY$params:$uri")
}

internal fun MutableList<String>.addMedia(media: JsonObject) {
    val uri = media.string("uri") ?: return
    val property =
        when (media.string("kind")) {
            "logo" -> "LOGO"
            "sound" -> "SOUND"
            else -> "PHOTO"
        }
    val match = Regex("^data:([^;]+);base64,(.+)$").matchEntire(uri)
    if (match != null) {
        add("$property;ENCODING=b;TYPE=${match.groupValues[1]}:${match.groupValues[2]}")
    } else {
        val mediaType = media.string("mediaType")?.let { ";MEDIATYPE=$it" }.orEmpty()
        add("$property;VALUE=URI$mediaType:$uri")
    }
}

internal fun MutableList<String>.addGender(contact: JsonObject) {
    val speakToAs = contact.objectValue("speakToAs") ?: return
    val sex =
        mapOf(
            "masculine" to "M",
            "feminine" to "F",
            "other" to "O",
            "none" to "N",
            "unknown" to "U",
        )[speakToAs.string("grammaticalGender")].orEmpty()
    val pronouns =
        speakToAs.objectValues("pronouns").firstOrNull()?.string("pronouns").orEmpty()
    if (sex.isNotEmpty() || pronouns.isNotEmpty()) {
        add("GENDER:$sex${pronouns.takeIf(String::isNotEmpty)?.let { ";$it" }.orEmpty()}")
    }
}

private const val YEAR_WIDTH = 4
private const val DATE_PART_WIDTH = 2
