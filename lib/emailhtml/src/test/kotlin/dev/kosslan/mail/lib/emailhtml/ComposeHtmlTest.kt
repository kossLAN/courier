package dev.kosslan.mail.lib.emailhtml

import java.time.Instant
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ComposeHtmlTest {
    @Test
    fun `returns empty paragraph for plain compose`() {
        assertEquals("<p><br></p>", buildInitialHtml(ComposeMode.COMPOSE))
    }

    @Test
    fun `returns empty paragraph when reply has no body`() {
        val reply = ReplyMetadata(from = ComposeAddress(email = "a@b.com"))

        assertEquals("<p><br></p>", buildInitialHtml(ComposeMode.REPLY, reply))
    }

    @Test
    fun `builds reply with quoted plain-text body and sender label`() {
        val html =
            buildInitialHtml(
                ComposeMode.REPLY,
                ReplyMetadata(
                    from = ComposeAddress(name = "Alice", email = "a@b.com"),
                    subject = "Hello",
                    body = "line one\nline two",
                    receivedAt = Instant.parse("2026-04-27T10:00:00Z"),
                ),
            )

        assertTrue(html.contains("<p><br></p>"))
        assertTrue(Regex("On .+, Alice wrote:").containsMatchIn(html))
        assertFalse(html.contains("a@b.com"))
        assertTrue(html.contains("<blockquote"))
        assertTrue(html.contains("line one<br>line two"))
    }

    @Test
    fun `falls back to the email address when the sender has no name`() {
        val html =
            buildInitialHtml(
                ComposeMode.REPLY,
                ReplyMetadata(
                    from = ComposeAddress(email = "a@b.com"),
                    body = "hi",
                    receivedAt = Instant.parse("2026-04-27T10:00:00Z"),
                ),
            )

        assertTrue(html.contains("a@b.com wrote:"))
    }

    @Test
    fun `uses HTML body when present, stripping dangerous tags`() {
        val html =
            buildInitialHtml(
                ComposeMode.REPLY,
                ReplyMetadata(
                    from = ComposeAddress(email = "x@y.com"),
                    body = "fallback",
                    htmlBody = "<p>safe</p><script>alert(1)</script>",
                ),
            )

        assertTrue(html.contains("<p>safe</p>"))
        assertFalse(html.contains("<script"))
    }

    @Test
    fun `forward includes Forwarded message header and From Subject lines`() {
        val html =
            buildInitialHtml(
                ComposeMode.FORWARD,
                ReplyMetadata(
                    from = ComposeAddress(name = "Bob", email = "b@c.com"),
                    subject = "Original Subject",
                    body = "forwarded body",
                    receivedAt = Instant.parse("2026-04-27T10:00:00Z"),
                ),
            )

        assertTrue(html.contains("Forwarded message"))
        assertTrue(html.contains("From: Bob"))
        assertTrue(html.contains("Subject: Original Subject"))
        assertTrue(html.contains("forwarded body"))
    }

    @Test
    fun `escapes HTML in plain-text quoted body`() {
        val html =
            buildInitialHtml(
                ComposeMode.REPLY,
                ReplyMetadata(
                    from = ComposeAddress(email = "a@b.com"),
                    body = "<script>x</script>",
                ),
            )

        assertFalse(html.contains("<script>x</script>"))
        assertTrue(html.contains("&lt;script&gt;x&lt;/script&gt;"))
    }

    @Test
    fun `returns empty string for empty input`() {
        assertEquals("", htmlToPlainText(""))
    }

    @Test
    fun `strips tags and decodes entities`() {
        assertEquals("hello & world", htmlToPlainText("<p>hello &amp; world</p>"))
    }

    @Test
    fun `converts br to newline`() {
        assertEquals("a\nb\nc", htmlToPlainText("a<br>b<br/>c"))
    }

    @Test
    fun `treats block boundaries as newlines`() {
        assertEquals("a\n\nb", htmlToPlainText("<p>a</p><p>b</p>"))
    }

    @Test
    fun `renders list items with bullet prefix`() {
        assertEquals("• one\n• two", htmlToPlainText("<ul><li>one</li><li>two</li></ul>"))
    }

    @Test
    fun `collapses excessive blank lines`() {
        assertEquals("a\n\nb", htmlToPlainText("<p>a</p><br><br><br><p>b</p>"))
    }

    @Test
    fun `decodes nbsp to space`() {
        assertEquals("hello world", htmlToPlainText("hello&nbsp;world"))
    }

    @Test
    fun `returns input unchanged when no data-cid is present`() {
        val html = """<p>hi <img src="https://x"></p>"""
        val output = rewriteInlineImages(html)

        assertEquals(html, output.html)
        assertEquals(emptyList<String>(), output.usedCids)
    }

    @Test
    fun `rewrites data-cid images to cid src and reports the CID`() {
        val output =
            rewriteInlineImages(
                """<p><img src="data:image/png;base64,xxx" data-cid="abc@x" alt="pic"></p>""",
            )

        assertTrue(output.html.contains("""src="cid:abc@x""""))
        assertFalse(output.html.contains("data-cid"))
        assertFalse(output.html.contains("data:image/png"))
        assertEquals(listOf("abc@x"), output.usedCids)
    }

    @Test
    fun `handles single-quoted attributes`() {
        val output = rewriteInlineImages("""<img src='data:image/png' data-cid='zzz' alt='x'>""")

        assertTrue(output.html.contains("""src="cid:zzz""""))
        assertEquals(listOf("zzz"), output.usedCids)
    }

    @Test
    fun `preserves alt attribute on rewritten images`() {
        val output = rewriteInlineImages("""<img src="data:" alt="my pic" data-cid="m1">""")

        assertTrue(output.html.contains("""alt="my pic""""))
    }

    @Test
    fun `reports each cid only once even if image referenced multiple times`() {
        val output =
            rewriteInlineImages(
                """<img src="data:" data-cid="dup"><img src="data:" data-cid="dup">""",
            )

        assertEquals(listOf("dup"), output.usedCids)
    }
}
