package dev.kosslan.mail.lib.emailhtml

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class EmailHtmlSanitizerTest {
    @Test
    fun `mXSS corpus leaves no executable markup or URI`() {
        mxssCorpus().forEach { (name, raw) ->
            val clean = sanitizeEmailHtml(raw)

            assertFalse(
                EXECUTABLE_MARKUP_REGEX.containsMatchIn(clean),
                "$name retained executable markup: $clean",
            )
            assertFalse(
                EXECUTABLE_URI_REGEX.containsMatchIn(clean),
                "$name retained an executable URI: $clean",
            )
            assertFalse(
                SRCSET_REGEX.containsMatchIn(clean),
                "$name retained an unsanitized srcset: $clean",
            )
        }
    }

    @Test
    fun `removes nested forbidden tags comments and event handlers`() {
        val raw =
            """
            <!-- <img src="https://tracker.invalid/pixel"> -->
            <p onclick="steal()">Hello</p>
            <style><script>alert(1)</script></style>
            <iframe src="https://evil.invalid"></iframe>
            """.trimIndent()

        val clean = sanitizeEmailHtml(raw)

        assertTrue(clean.contains("<p>Hello</p>"))
        assertFalse(clean.contains("onclick", ignoreCase = true))
        assertFalse(clean.contains("script", ignoreCase = true))
        assertFalse(clean.contains("iframe", ignoreCase = true))
        assertFalse(clean.contains("tracker.invalid"))
    }

    @Test
    fun `blocks encoded and control-character javascript URIs`() {
        val raw =
            """
            <a href="&#x6A;avascript:alert(1)">encoded</a>
            <a href="java&#10;script:alert(2)">control</a>
            """.trimIndent()

        val clean = sanitizeEmailHtml(raw)

        assertEquals(2, Regex("""href="#blocked"""").findAll(clean).count())
    }

    @Test
    fun `allows web mail cid and raster data URIs`() {
        val raw =
            """
            <a href="https://example.com">web</a>
            <a href="mailto:person@example.com">mail</a>
            <img src="cid:part-1">
            <img src="data:image/png;base64,AAAA">
            """.trimIndent()

        val clean = sanitizeEmailHtml(raw)

        assertTrue(clean.contains("https://example.com"))
        assertTrue(clean.contains("mailto:person@example.com"))
        assertTrue(clean.contains("cid:part-1"))
        assertTrue(clean.contains("data:image/png"))
    }

    @Test
    fun `blocks non-image data and unknown URI schemes`() {
        val clean =
            sanitizeEmailHtml(
                """
                <a href="intent://evil">intent</a>
                <img src="data:text/html;base64,AAAA">
                """.trimIndent(),
            )

        assertEquals(2, Regex("""="#blocked"""").findAll(clean).count())
    }

    @Test
    fun `allows only inert raster image data URIs`() {
        val clean =
            sanitizeEmailHtml(
                """
                <img src="data:image/webp;base64,AAAA">
                <img src="data:image/svg+xml;base64,AAAA">
                """.trimIndent(),
            )

        assertTrue(clean.contains("data:image/webp"))
        assertTrue(clean.contains("""src="#blocked""""))
    }

    @Test
    fun `plain text escapes markup and linkifies web URLs`() {
        val clean = plainTextToSafeHtml("""<b>Hi</b> https://example.com/a?x=1&y=2""")

        assertTrue(clean.startsWith("&lt;b&gt;Hi&lt;/b&gt;"))
        assertTrue(clean.contains("""href="https://example.com/a?x=1&amp;y=2""""))
        assertTrue(clean.contains("""rel="noopener noreferrer""""))
    }

    @Test
    fun `extracts unique CID references without brackets`() {
        val refs =
            extractCidRefs(
                """<img src="cid:<logo>"><img src='cid:logo'><img src="cid:chart">""",
            )

        assertEquals(listOf("logo", "chart"), refs)
    }

    @Test
    fun `remote-content blocking preserves CID and records blocked URLs`() {
        val document =
            wrapEmailHtml(
                """<img src="https://tracker.example/pixel"><img src="cid:logo">""",
                EmailHtmlOptions(blockRemoteImages = true, isDark = false),
            )

        assertTrue(document.contains("""data-blocked-src="https://tracker.example/pixel""""))
        assertTrue(document.contains("""src="cid:logo""""))
        assertFalse(document.contains("""<img src="https://tracker.example/pixel""""))
    }

    @Test
    fun `wrapped HTML has a no-script CSP and native-dark detection`() {
        val nativeDark =
            "<style>@media (prefers-color-scheme: dark) " +
                "{ body { color: white; } }</style>"
        val document = wrapEmailHtml(nativeDark, EmailHtmlOptions(isDark = true))

        assertTrue(hasNativeDarkMode(nativeDark))
        assertTrue(document.contains("script-src 'none'"))
        assertTrue(document.contains("""color-scheme: light"""))
        assertTrue(document.contains("filter: invert(1)"))
    }

    @Test
    fun `fixed width email gets a matching viewport so overview mode can fit it`() {
        val document =
            wrapEmailHtml(
                """<table width="800"><tr><td>Wide message</td></tr></table>""",
                EmailHtmlOptions(isDark = false),
            )

        assertTrue(document.contains("""<meta name="viewport" content="width=832">"""))
        assertFalse(document.contains("table-layout: fixed"))
        assertFalse(document.contains("!important"))
    }

    @Test
    fun `fluid email keeps the device width viewport`() {
        val document =
            wrapEmailHtml(
                """<p style="max-width:600px">Fluid message</p>""",
                EmailHtmlOptions(isDark = false),
            )

        assertTrue(
            document.contains(
                """<meta name="viewport" content="width=device-width, initial-scale=1">""",
            ),
        )
    }

    @Test
    fun `wrapped HTML scales images to their container`() {
        val document =
            wrapEmailHtml(
                """<p>Before</p><img src="cid:tall-photo" width="900" height="2400"><p>After</p>""",
                EmailHtmlOptions(isDark = false),
            )

        assertTrue(document.contains("img { max-width: 100%; height: auto; }"))
        assertFalse(document.contains("max-height: 480px"))
    }

    @Test
    fun `detects meaningful HTML and remote content`() {
        assertFalse(hasMeaningfulHtmlBody("<p>single wrapper</p>"))
        assertTrue(hasMeaningfulHtmlBody("<p>first</p><p>second</p>"))
        assertTrue(hasMeaningfulHtmlBody("<img src=\"cid:logo\">"))
        assertTrue(hasRemoteContent("<img src=\"//tracker.example/pixel\">"))
        assertFalse(hasRemoteContent("<img src=\"cid:logo\">"))
    }
}

private fun mxssCorpus(): List<Pair<String, String>> {
    val resource =
        checkNotNull(
            EmailHtmlSanitizerTest::class.java.getResourceAsStream("/mxss/corpus.tsv"),
        )
    return resource.bufferedReader().useLines { lines ->
        lines
            .filter(String::isNotBlank)
            .map { line ->
                val columns = line.split('\t', limit = 2)
                check(columns.size == 2) { "Invalid mXSS fixture: $line" }
                columns[0] to columns[1]
            }.toList()
    }
}

private val EXECUTABLE_MARKUP_REGEX =
    Regex(
        """(?i)(?:<(?:script|style|svg|math|iframe|object|embed|form)\b|\son[a-z]+\s*=)""",
    )
private val EXECUTABLE_URI_REGEX =
    Regex(
        """(?i)(?:javascript\s*:|data\s*:\s*image\s*/\s*svg\+xml)""",
    )
private val SRCSET_REGEX = Regex("""(?i)\bsrcset\s*=""")
