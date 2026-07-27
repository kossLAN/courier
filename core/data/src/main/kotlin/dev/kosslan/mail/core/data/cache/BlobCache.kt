package dev.kosslan.mail.core.data.cache

import dev.kosslan.mail.core.common.Clock
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Base64
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.withContext

internal interface BlobCache {
    suspend fun read(accountId: String, blobId: String): ByteArray?

    suspend fun write(accountId: String, blobId: String, bytes: ByteArray)

    suspend fun entries(accountId: String): List<CachedBlobEntry>

    suspend fun delete(entry: CachedBlobEntry)
}

internal data class CachedBlobEntry(
    val file: File,
    val sizeBytes: Long,
    val lastAccessedAtEpochMillis: Long,
)

internal class DiskBlobCache(
    private val root: File,
    private val ioDispatcher: CoroutineContext,
    private val clock: Clock,
) : BlobCache {
    override suspend fun read(accountId: String, blobId: String): ByteArray? =
        withContext(ioDispatcher) {
            val file = blobFile(accountId, blobId)
            if (!file.isFile) {
                null
            } else {
                file.setLastModified(clock.nowEpochMillis())
                file.readBytes()
            }
        }

    override suspend fun write(accountId: String, blobId: String, bytes: ByteArray) {
        withContext(ioDispatcher) {
            val target = blobFile(accountId, blobId)
            val parent = requireNotNull(target.parentFile)
            parent.mkdirs()
            val temporary = File.createTempFile(
                BLOB_TEMP_PREFIX,
                BLOB_TEMP_SUFFIX,
                parent,
            )
            try {
                temporary.writeBytes(bytes)
                Files.move(
                    temporary.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
                target.setLastModified(clock.nowEpochMillis())
            } finally {
                temporary.delete()
            }
        }
    }

    override suspend fun entries(accountId: String): List<CachedBlobEntry> =
        withContext(ioDispatcher) {
            accountDirectory(accountId)
                .listFiles()
                .orEmpty()
                .filter(File::isFile)
                .map { file ->
                    CachedBlobEntry(
                        file = file,
                        sizeBytes = file.length(),
                        lastAccessedAtEpochMillis = file.lastModified(),
                    )
                }
        }

    override suspend fun delete(entry: CachedBlobEntry) {
        withContext(ioDispatcher) {
            entry.file.delete()
        }
    }

    private fun blobFile(accountId: String, blobId: String): File =
        accountDirectory(accountId).resolve(blobId.safePathComponent())

    private fun accountDirectory(accountId: String): File = root.resolve(accountId.sha256())
}

internal object UnavailableBlobCache : BlobCache {
    override suspend fun read(accountId: String, blobId: String): ByteArray? = null

    override suspend fun write(accountId: String, blobId: String, bytes: ByteArray) = Unit

    override suspend fun entries(accountId: String): List<CachedBlobEntry> = emptyList()

    override suspend fun delete(entry: CachedBlobEntry) = Unit
}

private fun String.safePathComponent(): String =
    Base64.getUrlEncoder().withoutPadding().encodeToString(toByteArray(Charsets.UTF_8))

private fun String.sha256(): String = MessageDigest
    .getInstance("SHA-256")
    .digest(toByteArray(Charsets.UTF_8))
    .joinToString(separator = "") { byte -> "%02x".format(byte) }

private const val BLOB_TEMP_PREFIX = "blob-"
private const val BLOB_TEMP_SUFFIX = ".tmp"
