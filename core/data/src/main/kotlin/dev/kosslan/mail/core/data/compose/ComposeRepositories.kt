package dev.kosslan.mail.core.data.compose

/** Focused account-scoped repositories used by compose and template screens. */
public data class ComposeRepositories(
    public val drafts: ComposeRepository,
    public val identities: IdentityRepository,
    public val templates: TemplateRepository,
)
