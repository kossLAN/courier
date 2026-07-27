package dev.kosslan.mail.core.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DownloadFilenameTest {
    private val sample = buildSampleEmail()

    @Test
    fun `renders the default template and appends eml`() {
        val name = emailExportFilename(sample, DEFAULT_EMAIL_TEMPLATE)

        assertTrue(name.endsWith(".eml"))
        assertTrue(name.contains("2026-05-22"))
        assertTrue(name.contains("Alice"))
        assertTrue(name.contains("Bob"))
    }

    @Test
    fun `falls back to email eml when the template renders empty`() {
        assertEquals("email.eml", emailExportFilename(sample, ""))
    }

    @Test
    fun `applies the lowercase plus underscore transforms`() {
        val name =
            emailExportFilename(
                sample,
                EmailFilenameOptions(
                    template = "{from} {subject}",
                    lowercase = true,
                    spaceReplacement = SpaceReplacement.UNDERSCORE,
                ),
            )

        assertEquals(name.lowercase(), name)
        assertFalse(name.contains(' '))
    }

    @Test
    fun `strips diacritics when requested`() {
        val name =
            emailExportFilename(
                sample,
                EmailFilenameOptions(
                    template = "{subject}",
                    stripDiacritics = true,
                ),
            )

        assertTrue(name.contains("Gerat"))
        assertFalse(name.contains('ä'))
    }

    @Test
    fun `keeps the original name with the filename template`() {
        val name = attachmentDownloadFilename(sample, ATTACHMENT, "{filename}")

        assertEquals("Rechnung 2026.pdf", name)
    }

    @Test
    fun `re-appends the extension when the template omits it`() {
        val name = attachmentDownloadFilename(sample, ATTACHMENT, "{date_short} {name}")

        assertTrue(name.endsWith(".pdf"))
        assertTrue(name.contains("2026-05-22"))
    }

    @Test
    fun `falls back to the raw name when no email is provided`() {
        assertEquals("Rechnung 2026.pdf", attachmentDownloadFilename(null, ATTACHMENT))
    }

    private companion object {
        val ATTACHMENT =
            FilenameAttachment(
                name = "Rechnung 2026.pdf",
                type = "application/pdf",
            )
    }
}
