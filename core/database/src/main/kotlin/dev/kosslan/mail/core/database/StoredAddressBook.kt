package dev.kosslan.mail.core.database

/** Address book metadata cached under its owning JMAP account. */
public data class StoredAddressBook(
    public val accountId: String,
    public val id: String,
    public val name: String,
    public val description: String? = null,
    public val isDefault: Boolean = false,
    public val isSubscribed: Boolean = true,
    public val sortOrder: Int = 0,
    public val myRightsJson: String = "{}",
)
