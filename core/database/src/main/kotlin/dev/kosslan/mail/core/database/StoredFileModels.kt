package dev.kosslan.mail.core.database

/** Offline FileNode cache entry under its owning JMAP account. */
public data class StoredFileNode(
    public val accountId: String,
    public val id: String,
    public val parentId: String?,
    public val name: String,
    public val type: String,
    public val blobId: String?,
    public val size: Long?,
    public val created: String?,
    public val updated: String?,
    public val myRightsJson: String,
    public val shareWithJson: String,
    public val isShared: Boolean,
    public val accountName: String?,
)

/** Offline quota cache entry under its owning JMAP account. */
public data class StoredFileQuota(
    public val accountId: String,
    public val id: String,
    public val resourceType: String,
    public val used: Long,
    public val hardLimit: Long?,
    public val scope: String?,
    public val name: String?,
    public val description: String?,
)
