package dev.kosslan.mail.lib.emailhtml

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class EditorHtmlTest {
    private val base =
        EditorHtmlOptions(
            initialHtml = "<p><br></p>",
            placeholder = "Write…",
            colors = LIGHT_EDITOR_COLORS,
        )

    @Test
    fun `emits an inline script that parses as valid JavaScript`() {
        listOf(LIGHT_EDITOR_COLORS, DARK_EDITOR_COLORS).forEach { colors ->
            val script = extractScript(buildEditorHtml(base.copy(colors = colors)))
            assertTrue(script.startsWith("(function () {"))
            assertTrue(script.endsWith("true;"))
            assertFalse(script.contains(Regex("""/[^/\n]*/[a-z]*[a-z][a-z]+""")))
        }
    }

    @Test
    fun `emits no cooked-away backslashes in the script`() {
        assertFalse(extractScript(buildEditorHtml(base)).contains("\\"))
    }

    @Test
    fun `embeds initial content and placeholder as JSON strings`() {
        val html =
            buildEditorHtml(
                base.copy(
                    initialHtml = """<p>He said "hi" & left</p>""",
                    placeholder = """Say "something"…""",
                ),
            )

        assertTrue(html.contains(""""<p>He said \"hi\" & left</p>""""))
        assertTrue(html.contains("""data-placeholder="Say \"something\"…""""))
    }

    @Test
    fun `keeps the editor contenteditable and the bridge object wiring`() {
        val html = buildEditorHtml(base)
        val script = extractScript(html)

        assertTrue(html.contains("""<div id="editor" contenteditable="true""""))
        assertTrue(script.contains("window.__rne"))
        assertTrue(script.contains("AndroidEditor.postMessage"))
    }

    @Test
    fun `exposes the send-time getHtml readback on the bridge`() {
        val script = extractScript(buildEditorHtml(base))

        assertTrue(script.contains("getHtml: function (id)"))
        assertTrue(script.contains("post('htmlSnapshot', { id: id, html: editor.innerHTML })"))
    }

    private fun extractScript(html: String): String = requireNotNull(
        Regex("""<script>([\s\S]*?)</script>""")
            .find(html)
            ?.groupValues
            ?.get(1),
    ) {
        "page must contain an inline <script>"
    }.trim()
}

private val LIGHT_EDITOR_COLORS =
    EditorColorPalette(
        background = "#ffffff",
        text = "#1b1b1f",
        textMuted = "#74747d",
        textSecondary = "#46464f",
        border = "#c7c7d0",
        primary = "#385ca8",
        surfaceActive = "#eeeeF4",
    )

private val DARK_EDITOR_COLORS =
    EditorColorPalette(
        background = "#1b1b1f",
        text = "#e4e1e9",
        textMuted = "#92909a",
        textSecondary = "#c8c5cf",
        border = "#46464f",
        primary = "#adc6ff",
        surfaceActive = "#2a292f",
    )
