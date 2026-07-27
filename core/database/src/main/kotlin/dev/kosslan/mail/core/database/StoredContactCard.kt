package dev.kosslan.mail.core.database

/**
 * Opaque JSContact card cached under its owning JMAP account.
 *
 * [displayName] and [sortName] are extracted for stable offline lists; all
 * remaining JSContact properties, including anniversaries, remain in
 * [payloadJson].
 */
public data class StoredContactCard(
    public val accountId: String,
    public val id: String,
    public val addressBookIds: Set<String>,
    public val displayName: String,
    public val sortName: String,
    public val payloadJson: String,
)
