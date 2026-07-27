package dev.kosslan.mail.lib.vcard

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

internal fun jsonObject(vararg values: Pair<String, Any?>): JsonObject = JsonObject(
    values.mapNotNull { (key, value) ->
        value.toJsonElement()?.let { key to it }
    }.toMap(),
)

private fun Any?.toJsonElement(): JsonElement? = when (this) {
    null -> null

    is JsonElement -> this

    is String -> JsonPrimitive(this)

    is Boolean -> JsonPrimitive(this)

    is Number -> JsonPrimitive(this)

    is Map<*, *> ->
        JsonObject(
            entries.mapNotNull { (key, value) ->
                if (key is String) value.toJsonElement()?.let { key to it } else null
            }.toMap(),
        )

    is Iterable<*> -> JsonArray(mapNotNull(Any?::toJsonElement))

    else -> JsonPrimitive(toString())
}

internal fun JsonObject.string(name: String): String? =
    get(name)?.takeUnless { it is JsonNull }?.jsonPrimitive?.content

internal fun JsonObject.int(name: String): Int? = get(name)?.jsonPrimitive?.intOrNull

internal fun JsonObject.boolean(name: String): Boolean? = get(name)?.jsonPrimitive?.booleanOrNull

internal fun JsonObject.objectValue(name: String): JsonObject? = get(name) as? JsonObject

internal fun JsonObject.objectValues(name: String): List<JsonObject> =
    objectValue(name)?.values?.map(JsonElement::jsonObject).orEmpty()

internal fun JsonObject.arrayValues(name: String): List<JsonObject> =
    (get(name) as? JsonArray)?.map(JsonElement::jsonObject).orEmpty()

internal fun JsonObject.trueKeys(name: String): List<String> = objectValue(name)
    ?.filterValues { it.jsonPrimitive.booleanOrNull == true }
    ?.keys
    ?.toList()
    .orEmpty()

internal fun MutableMap<String, JsonElement>.addCollectionValue(
    collection: String,
    prefix: String,
    value: JsonObject,
) {
    val entries = (get(collection) as? JsonObject)?.toMutableMap() ?: linkedMapOf()
    entries["$prefix${entries.size}"] = value
    put(collection, JsonObject(entries))
}
