package dev.kosslan.mail.core.model

/**
 * One cached inbox message attributed to the account that owns it.
 *
 * Email and thread ids are only unique inside [accountId]; consumers must keep
 * the account id when opening or mutating [email].
 */
public data class UnifiedEmailSummary(
    public val accountId: String,
    public val accountName: String,
    public val accountEmail: String,
    public val email: EmailSummary,
)
