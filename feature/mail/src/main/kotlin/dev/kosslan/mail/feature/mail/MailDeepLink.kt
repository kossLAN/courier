package dev.kosslan.mail.feature.mail

/** Validated notification destination passed across the app-feature boundary. */
public data class MailDeepLink(
    public val emailId: String,
    public val threadId: String,
    public val subject: String?,
)
