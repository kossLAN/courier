package dev.kosslan.mail.core.database

internal fun EmailBodyCacheRow.toStored(): StoredEmailBodyCacheEntry = StoredEmailBodyCacheEntry(
    emailId = emailId,
    sizeBytes = sizeBytes,
    cachedAtEpochMillis = cachedAtEpochMillis,
    lastAccessedAtEpochMillis = lastAccessedAtEpochMillis,
)
