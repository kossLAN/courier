package dev.kosslan.mail.tools.l10n

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.Path
import kotlin.io.path.absolute
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlinx.serialization.json.Json

internal val SUPPORTED_LOCALES =
    listOf(
        LocaleSpec("en", "values"),
        LocaleSpec("cs", "values-cs"),
        LocaleSpec("de", "values-de"),
        LocaleSpec("es", "values-es"),
        LocaleSpec("fr", "values-fr"),
        LocaleSpec("it", "values-it"),
        LocaleSpec("ja", "values-ja"),
        LocaleSpec("ko", "values-ko"),
        LocaleSpec("lv", "values-lv"),
        LocaleSpec("nl", "values-nl"),
        LocaleSpec("pl", "values-pl"),
        LocaleSpec("pt", "values-pt"),
        LocaleSpec("ru", "values-ru"),
        LocaleSpec("uk", "values-uk"),
        LocaleSpec("zh", "values-zh-rCN"),
    )

public fun main(args: Array<String>) {
    val options = parseArguments(args)
    val source = options.requiredPath("source")
    val output = options.requiredPath("output")
    val nativeRoot = options.requiredPath("native-root")
    val report = options.requiredPath("report")
    val allowSourceDrift = options["allow-source-drift"]?.toBooleanStrictOrNull() ?: false
    val loadedLocales =
        SUPPORTED_LOCALES.associateWith { spec ->
            flattenLocale(Json.parseToJsonElement(readLocale(source, spec.tag)))
        }
    val english = loadedLocales.getValue(SUPPORTED_LOCALES.first())
    val sourceDrift =
        loadedLocales.mapValues { (_, locale) -> normalizeLocaleKeys(english, locale) }
    validateLocaleKeys(sourceDrift, allowSourceDrift)
    val locales = sourceDrift.mapValues { (_, drift) -> drift.values }
    val nativeCatalogs = readNativeCatalogs(nativeRoot)
    val native = readNativeCatalog(nativeRoot)
    val fallbackReport = sortedMapOf<String, Set<String>>()

    SUPPORTED_LOCALES.forEach { spec ->
        val localized = locales.getValue(spec)
        val entries = rnEntries(english, localized, native)
        writeResources(
            output.resolve(spec.resourceDirectory).resolve(GENERATED_RN_RESOURCE_FILE),
            entries,
            typoIgnoredNames =
                if (spec.tag == "en") {
                    emptySet()
                } else {
                    sourceDrift.getValue(spec).missingKeys
                },
            resourceLintIgnores = RN_REFERENCE_LINT_IGNORES,
        )
        if (spec.tag != "en") {
            val fallbacks = sortedSetOf<String>()
            nativeCatalogs.forEach { (module, catalog) ->
                val result = translatedNativeEntries(spec.tag, english, localized, catalog)
                writeResources(
                    nativeResourceOutputPath(nativeRoot, module, spec.resourceDirectory),
                    result.entries,
                    typoIgnoredNames = result.fallbackKeys,
                    lintIgnores = catalog.lintIgnores,
                )
                result.fallbackKeys.mapTo(fallbacks) { key -> "$module:$key" }
            }
            fallbackReport[spec.tag] = fallbacks
        }
    }
    writeReport(report, english.size, sourceDrift, fallbackReport)
}

private fun rnEntries(
    english: Map<String, String>,
    localized: Map<String, String>,
    native: NativeCatalog,
): List<ResourceEntry> {
    val nativeNames = native.strings.keys + native.plurals.keys
    return toResourceEntries(english, localized)
        .filterNot { it.name in nativeNames }
        .sortedBy(ResourceEntry::name)
}

private data class TranslatedEntries(
    val entries: List<ResourceEntry>,
    val fallbackKeys: Set<String>,
)

private fun translatedNativeEntries(
    localeTag: String,
    english: Map<String, String>,
    localized: Map<String, String>,
    native: NativeCatalog,
): TranslatedEntries {
    val nativeStrings = translateNativeStrings(native.strings, english, localized)
    val textEntries =
        native.strings.map { (name, value) ->
            ResourceEntry.Text(
                name = name,
                value =
                    positionalText(
                        nativeStrings.values.getValue(name),
                        placeholderOrder(value),
                    ),
            )
        }
    val adaptedPlurals =
        native.plurals.mapValues { (_, quantities) ->
            adaptPluralQuantities(localeTag, quantities)
        }
    val pluralValues =
        adaptedPlurals.flatMap { (name, quantities) ->
            quantities.map { (quantity, value) -> "${name}_$quantity" to value }
        }.toMap()
    val translatedPluralValues = translateNativeStrings(pluralValues, english, localized)
    val translatedPlurals =
        adaptedPlurals.map { (name, quantities) ->
            ResourceEntry.Plural(
                name = name,
                quantities =
                    quantities.mapValues { (quantity, value) ->
                        positionalText(
                            translatedPluralValues.values.getValue("${name}_$quantity"),
                            placeholderOrder(value),
                        )
                    },
            )
        }
    return TranslatedEntries(
        entries = (textEntries + translatedPlurals).sortedBy(ResourceEntry::name),
        fallbackKeys =
            nativeStrings.fallbackKeys +
                translatedPluralValues.fallbackKeys.map { key -> key.substringBeforeLast('_') },
    )
}

internal fun adaptPluralQuantities(
    localeTag: String,
    quantities: Map<String, String>,
): Map<String, String> {
    val required =
        when (localeTag) {
            "ja", "ko", "zh" -> listOf("other")
            "lv" -> listOf("zero", "one", "other")
            "cs", "pl", "ru", "uk" -> listOf("one", "few", "many", "other")
            else -> listOf("one", "other")
        }
    val other = requireNotNull(quantities["other"]) { "Native plural is missing other" }
    return required.associateWith { quantity -> quantities[quantity] ?: other }
}

private fun validateLocaleKeys(
    locales: Map<LocaleSpec, NormalizedLocale>,
    allowSourceDrift: Boolean,
) {
    val mismatches =
        locales.filterValues { it.missingKeys.isNotEmpty() || it.extraKeys.isNotEmpty() }
    require(allowSourceDrift || mismatches.isEmpty()) {
        buildString {
            appendLine("RN locale key drift detected.")
            mismatches.forEach { (spec, drift) ->
                appendLine(
                    "${spec.tag}: missing ${drift.missingKeys.size} keys " +
                        "${drift.missingKeys}; extra ${drift.extraKeys.size} keys ${drift.extraKeys}",
                )
            }
            append(
                "Fix the source locales or rerun with --allow-source-drift true " +
                    "to report and fall back.",
            )
        }
    }
}

private fun readLocale(source: Path, tag: String): String {
    val checkedOut = source.resolve("locales/$tag/common.json")
    if (checkedOut.exists()) return checkedOut.readText()
    val process =
        ProcessBuilder(
            "git",
            "-C",
            source.absolute().toString(),
            "show",
            "HEAD:locales/$tag/common.json",
        ).redirectErrorStream(true)
            .start()
    val text = process.inputStream.bufferedReader().use { it.readText() }
    check(process.waitFor() == 0) { "Could not read locale $tag:\n$text" }
    return text
}

private fun parseArguments(args: Array<String>): Map<String, String> {
    require(args.size % ARGUMENT_PARTS == 0) {
        "Usage: --source <rn-repo> --output <res-dir> --native-root <repo> --report <file>"
    }
    return args.toList().chunked(ARGUMENT_PARTS).associate { (flag, value) ->
        require(flag.startsWith("--")) { "Expected an option, got $flag" }
        flag.removePrefix("--") to value
    }
}

private fun Map<String, String>.requiredPath(name: String): Path =
    Path(requireNotNull(this[name]) { "Missing --$name" }).toAbsolutePath().normalize()

private fun writeReport(
    report: Path,
    rnKeyCount: Int,
    sourceDrift: Map<LocaleSpec, NormalizedLocale>,
    fallbacks: Map<String, Set<String>>,
) {
    Files.createDirectories(report.parent)
    Files.newBufferedWriter(report).use { writer ->
        writer.appendLine("# Generated localization report")
        writer.appendLine()
        writer.appendLine("- RN source keys: $rnKeyCount")
        writer.appendLine("- Locales: ${SUPPORTED_LOCALES.joinToString { it.tag }}")
        writer.appendLine("- Source key drift is preserved below; missing values use English.")
        writer.appendLine()
        writer.appendLine("## RN source drift")
        writer.appendLine()
        sourceDrift.forEach { (spec, drift) ->
            writer.appendLine(
                "- ${spec.tag}: ${drift.missingKeys.size} missing, ${drift.extraKeys.size} stale",
            )
            drift.missingKeys.sorted().forEach { key -> writer.appendLine("  - missing `$key`") }
            drift.extraKeys.sorted().forEach { key -> writer.appendLine("  - stale `$key`") }
        }
        writer.appendLine()
        writer.appendLine(
            "Native-only English fallbacks are listed so new copy cannot disappear silently.",
        )
        writer.appendLine()
        fallbacks.forEach { (tag, keys) ->
            writer.appendLine("## $tag (${keys.size} fallbacks)")
            writer.appendLine()
            keys.sorted().forEach { key -> writer.appendLine("- `$key`") }
            writer.appendLine()
        }
    }
}

private const val ARGUMENT_PARTS = 2

private val RN_REFERENCE_LINT_IGNORES =
    setOf(
        "ImpliedQuantity",
        "MissingQuantity",
        "StringFormatCount",
        "TypographyDashes",
        "TypographyEllipsis",
        "TypographyOther",
        "Typos",
        "UnusedQuantity",
        "UnusedResources",
    )
