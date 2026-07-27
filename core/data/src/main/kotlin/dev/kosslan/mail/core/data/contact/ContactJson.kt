package dev.kosslan.mail.core.data.contact

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

internal fun JsonObject.string(name: String): String? = get(name)?.jsonPrimitive?.content

internal fun JsonObject.int(name: String): Int? = get(name)?.jsonPrimitive?.intOrNull

internal fun JsonObject.boolean(name: String): Boolean? = get(name)?.jsonPrimitive?.booleanOrNull

internal fun JsonObject.objectValue(name: String): JsonObject? = get(name) as? JsonObject

internal fun JsonObject.objectEntries(name: String): List<Pair<String, JsonObject>> =
    objectValue(name)?.mapNotNull { (id, value) ->
        (value as? JsonObject)?.let { id to it }
    }.orEmpty()

internal fun JsonObject.objectValues(name: String): List<JsonObject> =
    objectEntries(name).map(Pair<String, JsonObject>::second)

internal fun JsonObject.objectValuesFromArray(parent: String, name: String): List<JsonObject> =
    (objectValue(parent)?.get(name) as? JsonArray)?.map(JsonElement::jsonObject).orEmpty()

internal fun JsonObject.trueKeys(name: String): Set<String> = objectValue(name)
    ?.filterValues { it.jsonPrimitive.booleanOrNull == true }
    ?.keys
    .orEmpty()
