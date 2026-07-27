package dev.kosslan.mail.core.data.contact

import dev.kosslan.mail.core.model.ContactKind
import kotlinx.serialization.json.JsonObject

internal fun JsonObject.contactDisplayName(): String {
    val components = objectValuesFromArray("name", "components")
    val ordered =
        listOf("given", "given2", "middle", "surname")
            .mapNotNull { kind ->
                components.firstOrNull { it.string("kind") == kind }?.string("value")
            }.joinToString(" ")
    return ordered.ifBlank {
        objectValue("name")?.string("full")
            ?: objectValues("nicknames").firstOrNull()?.string("name")
            ?: objectValues("organizations").firstOrNull()?.string("name")
            ?: objectValues("emails").firstOrNull()?.string("address")
            ?: ""
    }
}

internal fun JsonObject.nameComponent(kind: String): String =
    objectValuesFromArray("name", "components")
        .firstOrNull { it.string("kind") == kind }
        ?.string("value")
        .orEmpty()

internal fun String?.toContactKind(): ContactKind =
    ContactKind.entries.firstOrNull { it.name.equals(this, ignoreCase = true) }
        ?: ContactKind.INDIVIDUAL

internal fun normalizeMemberId(value: String): String = value.removePrefix("urn:uuid:")
