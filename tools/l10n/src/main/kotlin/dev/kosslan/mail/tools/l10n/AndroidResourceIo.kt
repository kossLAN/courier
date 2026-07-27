package dev.kosslan.mail.tools.l10n

import java.nio.file.Files
import java.nio.file.Path
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

internal fun readNativeCatalog(root: Path): NativeCatalog {
    val catalogs = readNativeCatalogs(root)
    val strings = sortedMapOf<String, String>()
    val plurals = sortedMapOf<String, Map<String, String>>()
    val lintIgnores = sortedMapOf<String, Set<String>>()
    catalogs.values.forEach { catalog ->
        catalog.strings.forEach { (name, value) ->
            putConsistent(strings, name, value, root)
        }
        catalog.plurals.forEach { (name, value) ->
            putConsistent(plurals, name, value, root)
        }
        catalog.lintIgnores.forEach { (name, value) ->
            putConsistent(lintIgnores, name, value, root)
        }
    }
    return NativeCatalog(strings, plurals, lintIgnores)
}

internal fun readNativeCatalogs(root: Path): Map<String, NativeCatalog> {
    val catalogs = sortedMapOf<String, NativeCatalog>()
    Files.walk(root).use { paths ->
        paths
            .filter { path -> path.endsWith("src/main/res/values/strings.xml") }
            .sorted()
            .forEach { path ->
                val strings = sortedMapOf<String, String>()
                val plurals = sortedMapOf<String, Map<String, String>>()
                val lintIgnores = sortedMapOf<String, Set<String>>()
                readResourceFile(path, strings, plurals, lintIgnores)
                val module = root.relativize(path.moduleRoot()).invariantPath()
                catalogs[module] = NativeCatalog(strings, plurals, lintIgnores)
            }
    }
    return catalogs
}

internal fun nativeResourceOutputPath(
    root: Path,
    module: String,
    resourceDirectory: String,
): Path = root.resolve(module)
    .resolve("src/main/res")
    .resolve(resourceDirectory)
    .resolve(GENERATED_NATIVE_RESOURCE_FILE)

private fun readResourceFile(
    path: Path,
    strings: MutableMap<String, String>,
    plurals: MutableMap<String, Map<String, String>>,
    lintIgnores: MutableMap<String, Set<String>>,
) {
    val factory =
        DocumentBuilderFactory.newInstance().apply {
            setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
            setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "")
            setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "")
        }
    val document = factory.newDocumentBuilder().parse(path.toFile())
    val root = document.documentElement
    for (index in 0 until root.childNodes.length) {
        val node = root.childNodes.item(index)
        if (node !is Element) continue
        val name = node.getAttribute("name")
        val ignoredChecks =
            node.getAttribute("tools:ignore")
                .split(',')
                .map(String::trim)
                .filter(String::isNotEmpty)
                .toSet()
        if (ignoredChecks.isNotEmpty()) {
            putConsistent(lintIgnores, name, ignoredChecks, path)
        }
        when (node.tagName) {
            "string" -> putConsistent(strings, name, node.textContent, path)

            "plurals" ->
                putConsistent(
                    plurals,
                    name,
                    readQuantities(node),
                    path,
                )
        }
    }
}

private fun readQuantities(element: Element): Map<String, String> {
    val quantities = linkedMapOf<String, String>()
    for (index in 0 until element.childNodes.length) {
        val node = element.childNodes.item(index)
        if (node is Element && node.tagName == "item") {
            quantities[node.getAttribute("quantity")] = node.textContent
        }
    }
    return quantities
}

private fun <T> putConsistent(
    destination: MutableMap<String, T>,
    name: String,
    value: T,
    path: Path,
) {
    val previous = destination.putIfAbsent(name, value)
    require(previous == null || previous == value) {
        "Native resource $name has conflicting values; last seen in $path"
    }
}

private fun Path.endsWith(suffix: String): Boolean = toString().replace('\\', '/').endsWith(suffix)

private fun Path.moduleRoot(): Path {
    var current = this
    repeat(RESOURCE_PATH_PARENT_COUNT) { current = requireNotNull(current.parent) }
    return current
}

private fun Path.invariantPath(): String = toString().replace('\\', '/')

internal const val GENERATED_RN_RESOURCE_FILE = "generated_rn_strings.xml"
internal const val GENERATED_NATIVE_RESOURCE_FILE = "generated_native_strings.xml"
private const val RESOURCE_PATH_PARENT_COUNT = 5
