package dev.kosslan.mail.core.data.cache

import dev.kosslan.mail.core.common.Clock
import java.nio.file.Path
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class DiskBlobCacheTest {
    @TempDir
    lateinit var directory: Path

    @Test
    fun `stores blobs below the opaque account directory and touches them on read`() = runTest {
        var now = 100L
        val cache =
            DiskBlobCache(
                root = directory.resolve("blobs").toFile(),
                ioDispatcher = Dispatchers.Unconfined,
                clock = Clock { now },
            )

        cache.write("account@example.com", "blob/unsafe", byteArrayOf(1, 2, 3))
        now = 200L
        val result = cache.read("account@example.com", "blob/unsafe")

        assertArrayEquals(byteArrayOf(1, 2, 3), result)
        val entry = cache.entries("account@example.com").single()
        assertEquals(3, entry.sizeBytes)
        assertEquals(200, entry.lastAccessedAtEpochMillis)
        assertTrue(
            requireNotNull(requireNotNull(entry.file.parentFile).parentFile) ==
                directory.resolve("blobs").toFile(),
        )
    }

    @Test
    fun `deletes only the selected cached blob`() = runTest {
        val cache =
            DiskBlobCache(
                root = directory.resolve("blobs").toFile(),
                ioDispatcher = Dispatchers.Unconfined,
                clock = Clock { 100 },
            )
        cache.write("account", "blob-1", byteArrayOf(1))
        cache.write("account", "blob-2", byteArrayOf(2))
        val first = cache.entries("account").first()

        cache.delete(first)

        assertEquals(1, cache.entries("account").size)
    }
}
