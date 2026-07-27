package dev.kosslan.mail.tools.l10n

import java.util.TreeMap
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal sealed interface ResourceEntry {
    val name: String

    data class Text(override val name: String, val value: String) : ResourceEntry

    data class Plural(override val name: String, val quantities: Map<String, String>) :
        ResourceEntry
}

internal data class NativeTranslation(
    val values: Map<String, String>,
    val fallbackKeys: Set<String>,
)

internal data class NormalizedLocale(
    val values: Map<String, String>,
    val missingKeys: Set<String>,
    val extraKeys: Set<String>,
)

internal fun normalizeLocaleKeys(
    english: Map<String, String>,
    localized: Map<String, String>,
): NormalizedLocale {
    val missing = english.keys - localized.keys
    val extra = localized.keys - english.keys
    return NormalizedLocale(
        values = english.mapValues { (key, value) -> localized[key] ?: value },
        missingKeys = missing,
        extraKeys = extra,
    )
}

internal fun flattenLocale(root: JsonElement): Map<String, String> {
    val output = TreeMap<String, String>()
    flatten(root, emptyList(), output)
    return output
}

private fun flatten(element: JsonElement, path: List<String>, output: MutableMap<String, String>) {
    when (element) {
        is JsonObject ->
            element.forEach { (key, value) ->
                flatten(value, path + key, output)
            }

        is JsonPrimitive -> {
            require(element.isString) { "Locale value at ${path.joinToString(".")} is not text" }
            val resourceName = path.joinToString("_").toResourceName()
            require(output.put(resourceName, element.content) == null) {
                "Locale keys collide at $resourceName"
            }
        }

        else -> error("Locale value at ${path.joinToString(".")} is not a string or object")
    }
}

private fun String.toResourceName(): String = lowercase()
    .replace(RESOURCE_NAME_PATTERN, "_")
    .trim('_')
    .let { name -> if (name.firstOrNull()?.isDigit() == true) "key_$name" else name }

internal fun toResourceEntries(
    english: Map<String, String>,
    localized: Map<String, String>,
): List<ResourceEntry> {
    require(english.keys == localized.keys) {
        val missing = english.keys - localized.keys
        val extra = localized.keys - english.keys
        "Locale key mismatch. Missing=$missing Extra=$extra"
    }
    val pluralBases =
        english.keys
            .filter { it.endsWith(ONE_SUFFIX) }
            .map { it.removeSuffix(ONE_SUFFIX) }
            .filter { "${it}$OTHER_SUFFIX" in english }
            .toSet()
    val pluralKeys =
        pluralBases.flatMapTo(mutableSetOf()) { base ->
            PLURAL_QUANTITIES.map { quantity -> "${base}_$quantity" }
                .filter(english::containsKey)
        }
    val textEntries =
        english.keys
            .filterNot(pluralKeys::contains)
            .map { key ->
                ResourceEntry.Text(
                    name = key,
                    value = positionalResource(key, english.getValue(key), localized.getValue(key)),
                )
            }
    val pluralEntries =
        pluralBases.map { base ->
            val quantityKeys =
                PLURAL_QUANTITIES
                    .map { quantity -> quantity to "${base}_$quantity" }
                    .filter { (_, key) -> key in english }
            val order =
                quantityKeys
                    .flatMap { (_, key) -> placeholderOrder(english.getValue(key)) }
                    .distinct()
            ResourceEntry.Plural(
                name = base,
                quantities =
                    quantityKeys.associate { (quantity, key) ->
                        quantity to
                            runCatching { positionalText(localized.getValue(key), order) }
                                .getOrElse { error("$key: ${it.message}") }
                    },
            )
        }
    return (textEntries + pluralEntries).sortedBy(ResourceEntry::name)
}

private fun positionalResource(key: String, english: String, localized: String): String =
    runCatching { positionalText(localized, placeholderOrder(english)) }
        .getOrElse { error("$key: ${it.message}") }

internal fun translateNativeStrings(
    native: Map<String, String>,
    englishRn: Map<String, String>,
    localizedRn: Map<String, String>,
): NativeTranslation {
    val fallbacks = mutableSetOf<String>()
    val translated =
        native.mapValues { (name, englishValue) ->
            val direct =
                name.takeIf { englishRn[it] == englishValue }
                    ?.let(localizedRn::get)
            direct ?: uniqueTranslation(englishValue, englishRn, localizedRn)
                ?: englishValue.also { fallbacks += name }
        }
    return NativeTranslation(translated, fallbacks)
}

private fun uniqueTranslation(
    englishValue: String,
    englishRn: Map<String, String>,
    localizedRn: Map<String, String>,
): String? {
    val candidates =
        englishRn
            .filterValues { it == englishValue }
            .keys
            .mapNotNull(localizedRn::get)
            .distinct()
    return candidates.singleOrNull()
}

private val RESOURCE_NAME_PATTERN = Regex("[^a-z0-9_]+")
private val PLURAL_QUANTITIES = listOf("zero", "one", "two", "few", "many", "other")
private const val ONE_SUFFIX = "_one"
private const val OTHER_SUFFIX = "_other"
