package dev.kosslan.mail.tools.l10n

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.readText
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class LocaleConverterTest {
    @TempDir
    lateinit var temporaryDirectory: Path

    @Test
    fun `nested locale keys become stable snake case resources`() {
        val root =
            Json.parseToJsonElement(
                """{"settings":{"tabs":{"content_senders":"Content & Senders"}}}""",
            )

        assertEquals(
            mapOf("settings_tabs_content_senders" to "Content & Senders"),
            flattenLocale(root),
        )
    }

    @Test
    fun `translated named placeholders retain english argument positions`() {
        val english = "From {sender} to {recipient}"
        val translated = "An {recipient} von {sender}"

        assertEquals(
            "An %2\$s von %1\$s",
            positionalText(translated, placeholderOrder(english)),
        )
    }

    @Test
    fun `paired one and other keys become an android plural`() {
        val resources =
            toResourceEntries(
                mapOf(
                    "senders_count_one" to "1 sender",
                    "senders_count_other" to "{count} senders",
                ),
                mapOf(
                    "senders_count_one" to "1 sender",
                    "senders_count_other" to "{count} senders",
                ),
            )

        assertEquals(1, resources.size)
        val plural = resources.single() as ResourceEntry.Plural
        assertEquals("senders_count", plural.name)
        assertEquals("1 sender", plural.quantities.getValue("one"))
        assertEquals("%1\$s senders", plural.quantities.getValue("other"))
    }

    @Test
    fun `native strings reuse unique RN translations and report english fallbacks`() {
        val result =
            translateNativeStrings(
                native = mapOf("mail_compose" to "Compose", "native_only" to "Native only"),
                englishRn = mapOf("sidebar_compose" to "Compose"),
                localizedRn = mapOf("sidebar_compose" to "Verfassen"),
            )

        assertEquals("Verfassen", result.values.getValue("mail_compose"))
        assertEquals("Native only", result.values.getValue("native_only"))
        assertTrue("native_only" in result.fallbackKeys)
    }

    @Test
    fun `source drift uses english only when explicitly allowed and remains reported`() {
        val result =
            normalizeLocaleKeys(
                english = mapOf("kept" to "Kept", "missing" to "Missing"),
                localized = mapOf("kept" to "Behalten", "stale" to "Alt"),
            )

        assertEquals(mapOf("kept" to "Behalten", "missing" to "Missing"), result.values)
        assertEquals(setOf("missing"), result.missingKeys)
        assertEquals(setOf("stale"), result.extraKeys)
    }

    @Test
    fun `native catalogs retain their owning Android module`() {
        writeStrings(
            temporaryDirectory.resolve("app/src/main/res/values/strings.xml"),
            "app_name",
            "Bulwark",
        )
        writeStrings(
            temporaryDirectory.resolve("feature/settings/src/main/res/values/strings.xml"),
            "settings_title",
            "Settings",
            lintIgnore = "TypographyDashes",
        )

        val catalogs = readNativeCatalogs(temporaryDirectory)

        assertEquals(setOf("app", "feature/settings"), catalogs.keys)
        assertEquals("Bulwark", catalogs.getValue("app").strings.getValue("app_name"))
        assertEquals(
            "Settings",
            catalogs.getValue("feature/settings").strings.getValue("settings_title"),
        )
        assertEquals(
            setOf("TypographyDashes"),
            catalogs.getValue("feature/settings").lintIgnores.getValue("settings_title"),
        )
        assertEquals(
            temporaryDirectory.resolve(
                "feature/settings/src/main/res/values-de/generated_native_strings.xml",
            ),
            nativeResourceOutputPath(
                temporaryDirectory,
                "feature/settings",
                "values-de",
            ),
        )
    }

    @Test
    fun `generated English fallbacks alone ignore locale specific typo lint`() {
        val output = temporaryDirectory.resolve("values-pt/generated_native_strings.xml")

        writeResources(
            path = output,
            entries =
                listOf(
                    ResourceEntry.Text("translated", "Câmera"),
                    ResourceEntry.Text("fallback", "Camera"),
                ),
            typoIgnoredNames = setOf("fallback"),
            resourceLintIgnores = setOf("UnusedResources"),
        )

        val xml = output.readText()
        assertTrue("""tools:ignore="UnusedResources"""" in xml)
        assertTrue("""<string name="translated">Câmera</string>""" in xml)
        assertTrue(
            """<string name="fallback" tools:ignore="Typos">Camera</string>""" in xml,
        )
        assertTrue("English fallback values intentionally ignore locale-specific typo lint." in xml)
    }

    @Test
    fun `native plurals are adapted to each Android locale quantity set`() {
        val english = mapOf("one" to "%1\$d member", "other" to "%1\$d members")

        assertEquals(
            mapOf("other" to "%1\$d members"),
            adaptPluralQuantities("ja", english),
        )
        assertEquals(
            mapOf(
                "one" to "%1\$d member",
                "few" to "%1\$d members",
                "many" to "%1\$d members",
                "other" to "%1\$d members",
            ),
            adaptPluralQuantities("cs", english),
        )
    }

    private fun writeStrings(path: Path, name: String, value: String, lintIgnore: String? = null) {
        Files.createDirectories(path.parent)
        val namespace =
            if (lintIgnore == null) "" else """ xmlns:tools="http://schemas.android.com/tools""""
        val lintAttribute = if (lintIgnore == null) "" else """ tools:ignore="$lintIgnore""""
        Files.writeString(
            path,
            """
            <?xml version="1.0" encoding="utf-8"?>
            <resources$namespace>
                <string name="$name"$lintAttribute>$value</string>
            </resources>
            """.trimIndent(),
        )
    }
}
