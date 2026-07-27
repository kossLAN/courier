package dev.kosslan.mail.lib.emailhtml

/** Rendering choices applied while producing a complete email HTML document. */
public data class EmailHtmlOptions(
    /** Whether remote image and CSS URLs are removed from the document. */
    public val blockRemoteImages: Boolean = false,
    /** Whether the host uses the dark Material color scheme. */
    public val isDark: Boolean = true,
)
