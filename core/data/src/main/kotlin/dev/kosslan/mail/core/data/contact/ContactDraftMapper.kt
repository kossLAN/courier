package dev.kosslan.mail.core.data.contact

import dev.kosslan.mail.core.model.ContactDraft
import dev.kosslan.mail.core.model.ContactEmail
import dev.kosslan.mail.core.model.ContactPhone
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject

internal fun ContactDraft.toJson(): JsonObject = buildJsonObject {
    put("kind", JsonPrimitive(kind.name.lowercase()))
    putContactName(this@toJson)
    putEmails(emails)
    putPhones(phones)
    putDetails(this@toJson)
    if (keywords.isNotEmpty()) put("keywords", keywords.toTrueObject())
    if (memberIds.isNotEmpty()) {
        put("members", memberIds.map(::normalizeMemberId).toSet().toTrueObject())
    }
}

private fun JsonObjectBuilder.putContactName(draft: ContactDraft) {
    put(
        "name",
        buildJsonObject {
            put("full", JsonPrimitive(draft.displayName))
            put(
                "components",
                buildJsonArray {
                    if (draft.givenName.isNotBlank()) {
                        add(nameComponent("given", draft.givenName))
                    }
                    if (draft.surname.isNotBlank()) {
                        add(nameComponent("surname", draft.surname))
                    }
                    if (
                        draft.givenName.isBlank() &&
                        draft.surname.isBlank() &&
                        draft.displayName.isNotBlank()
                    ) {
                        add(nameComponent("given", draft.displayName))
                    }
                },
            )
            put("isOrdered", JsonPrimitive(true))
        },
    )
}

private fun JsonObjectBuilder.putEmails(emails: List<ContactEmail>) {
    putObjectMap(
        "emails",
        emails.associate { email ->
            email.id to
                buildJsonObject {
                    put("address", JsonPrimitive(email.address))
                    email.label?.let { put("label", JsonPrimitive(it)) }
                    email.preference?.let { put("pref", JsonPrimitive(it)) }
                    putContexts(email.isWork, email.isPrivate)
                }
        },
    )
}

private fun JsonObjectBuilder.putPhones(phones: List<ContactPhone>) {
    putObjectMap(
        "phones",
        phones.associate { phone ->
            phone.id to
                buildJsonObject {
                    put("number", JsonPrimitive(phone.number))
                    phone.label?.let { put("label", JsonPrimitive(it)) }
                    phone.preference?.let { put("pref", JsonPrimitive(it)) }
                    putContexts(phone.isWork, phone.isPrivate)
                    if (phone.features.isNotEmpty()) {
                        put("features", phone.features.toTrueObject())
                    }
                }
        },
    )
}

private fun JsonObjectBuilder.putDetails(draft: ContactDraft) {
    draft.organization?.takeIf(String::isNotBlank)?.let {
        putObjectMap(
            "organizations",
            mapOf("o0" to buildJsonObject { put("name", JsonPrimitive(it)) }),
        )
    }
    draft.title?.takeIf(String::isNotBlank)?.let {
        putObjectMap(
            "titles",
            mapOf(
                "t0" to buildJsonObject {
                    put("name", JsonPrimitive(it))
                    put("kind", JsonPrimitive("title"))
                },
            ),
        )
    }
    draft.notes?.takeIf(String::isNotBlank)?.let {
        putObjectMap(
            "notes",
            mapOf("n0" to buildJsonObject { put("note", JsonPrimitive(it)) }),
        )
    }
}

private fun nameComponent(kind: String, value: String): JsonObject = buildJsonObject {
    put("kind", JsonPrimitive(kind))
    put("value", JsonPrimitive(value))
}

private fun Set<String>.toTrueObject(): JsonObject =
    JsonObject(associateWith { JsonPrimitive(true) })

private fun JsonObjectBuilder.putObjectMap(name: String, values: Map<String, JsonObject>) {
    if (values.isNotEmpty()) put(name, JsonObject(values))
}

private fun JsonObjectBuilder.putContexts(isWork: Boolean, isPrivate: Boolean) {
    if (isWork || isPrivate) {
        put(
            "contexts",
            buildJsonObject {
                if (isWork) put("work", JsonPrimitive(true))
                if (isPrivate) put("private", JsonPrimitive(true))
            },
        )
    }
}
