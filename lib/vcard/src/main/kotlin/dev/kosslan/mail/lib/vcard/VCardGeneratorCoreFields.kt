package dev.kosslan.mail.lib.vcard

import kotlinx.serialization.json.JsonObject

internal fun MutableList<String>.addName(contact: JsonObject) {
    val name = contact.objectValue("name") ?: return
    val components = name.arrayValues("components")
    fun component(vararg kinds: String): String =
        components.firstOrNull { it.string("kind") in kinds }?.string("value").orEmpty()
    val given = component("given")
    val surname = component("surname")
    val prefix = component("title", "prefix")
    val suffix = component("generation", "suffix")
    val additional = component("given2", "additional", "middle")
    val formatted =
        listOf(prefix, given, additional, surname, suffix)
            .filter(String::isNotEmpty)
            .joinToString(" ")
            .ifEmpty { name.string("full").orEmpty() }
    if (formatted.isEmpty()) return
    add("FN:${encodeVCardValue(formatted)}")
    add(
        "N:" +
            listOf(surname, given, additional, prefix, suffix)
                .joinToString(";") { encodeVCardValue(it) },
    )
}

internal fun MutableList<String>.addEmail(email: JsonObject) {
    val address = email.string("address")?.takeIf(String::isNotEmpty) ?: return
    val params = propertyParams(contextType(email.objectValue("contexts")), email.int("pref"))
    add("EMAIL$params:$address")
}

internal fun MutableList<String>.addPhone(phone: JsonObject) {
    val number = phone.string("number")?.takeIf(String::isNotEmpty) ?: return
    val types =
        buildList {
            contextType(phone.objectValue("contexts"))?.let(::add)
            addAll(phone.trueKeys("features").map(String::uppercase))
        }.joinToString(",").takeIf(String::isNotEmpty)
    add("TEL${propertyParams(types, phone.int("pref"))}:$number")
}

internal fun MutableList<String>.addOrganization(organization: JsonObject) {
    val values =
        buildList {
            add(organization.string("name").orEmpty())
            addAll(organization.arrayValues("units").mapNotNull { it.string("name") })
        }
    if (values.any(String::isNotEmpty)) {
        add("ORG:${values.joinToString(";") { encodeVCardValue(it) }}")
    }
}

internal fun MutableList<String>.addTitle(title: JsonObject) {
    val name = title.string("name")?.takeIf(String::isNotEmpty) ?: return
    val property = if (title.string("kind") == "role") "ROLE" else "TITLE"
    add("$property:${encodeVCardValue(name)}")
}

internal fun MutableList<String>.addAddress(address: JsonObject) {
    val values =
        listOf(
            "",
            "",
            address.string("street").orEmpty(),
            address.string("locality").orEmpty(),
            address.string("region").orEmpty(),
            address.string("postcode").orEmpty(),
            address.string("country").orEmpty(),
        )
    val extras =
        listOfNotNull(
            contextType(address.objectValue("contexts"))?.let { "TYPE=$it" },
            address.string("countryCode")?.let { "CC=$it" },
            address.int("pref")?.let { "PREF=$it" },
        )
    val params = extras.joinToString(";", prefix = if (extras.isEmpty()) "" else ";")
    add("ADR$params:${values.joinToString(";") { encodeVCardValue(it) }}")
}

internal fun contextType(contexts: JsonObject?): String? = when {
    contexts?.boolean("work") == true -> "WORK"
    contexts?.boolean("private") == true -> "HOME"
    else -> null
}

internal fun propertyParams(type: String?, preference: Int?): String =
    listOfNotNull(type?.let { "TYPE=$it" }, preference?.let { "PREF=$it" })
        .joinToString(";", prefix = if (type == null && preference == null) "" else ";")
