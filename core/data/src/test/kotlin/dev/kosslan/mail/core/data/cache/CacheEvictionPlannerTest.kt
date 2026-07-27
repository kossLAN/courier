package dev.kosslan.mail.core.data.cache

import dev.kosslan.mail.core.model.OfflineCacheSettings
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class CacheEvictionPlannerTest {
    @Test
    fun `disabled cache evicts every body and blob`() {
        val entries =
            listOf(
                CacheEntry.Body("email", 10, 100),
                CacheEntry.Blob(CachedBlobEntry(java.io.File("blob"), 20, 200)),
            )

        val result =
            CacheEvictionPlanner.plan(
                entries = entries,
                settings = OfflineCacheSettings(enabled = false),
                nowEpochMillis = 300,
            )

        assertEquals(entries.toSet(), result.toSet())
    }

    @Test
    fun `evicts expired entries then oldest entries across both stores to meet size limit`() {
        val expired = CacheEntry.Body("expired", 100, 1)
        val oldestBlob = CacheEntry.Blob(CachedBlobEntry(java.io.File("old"), 600_000, 90_000_000))
        val newestBody = CacheEntry.Body("new", 600_000, 100_000_000)

        val result =
            CacheEvictionPlanner.plan(
                entries = listOf(expired, oldestBlob, newestBody),
                settings = OfflineCacheSettings(enabled = true, days = 1, maxMegabytes = 1),
                nowEpochMillis = 100_000_000,
            )

        assertEquals(setOf(expired, oldestBlob), result.toSet())
    }
}
