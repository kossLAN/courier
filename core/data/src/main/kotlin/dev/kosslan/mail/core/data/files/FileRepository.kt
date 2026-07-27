package dev.kosslan.mail.core.data.files

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.model.FileNode
import dev.kosslan.mail.core.model.FileNodeKey
import dev.kosslan.mail.core.model.FileNodeRights
import dev.kosslan.mail.core.model.FilePrincipal
import dev.kosslan.mail.core.model.FileQuota
import kotlinx.coroutines.flow.Flow

/** Storage Access Framework document selected for upload. */
public data class FileUploadSource(
    public val contentUri: String,
    public val name: String,
    public val type: String = "application/octet-stream",
)

/** Downloaded content passed to the UI for a user-selected destination. */
public data class DownloadedFile(
    public val name: String,
    public val type: String,
    public val bytes: ByteArray,
)

/** Cache-first files boundary exposed to the Files feature. */
@Suppress("TooManyFunctions") // One cohesive offline-first Files CRUD and sharing boundary.
public interface FileRepository {
    /** Whether the active session supports principal-based sharing. */
    public val supportsSharing: Boolean

    /** Observes the complete cached FileNode snapshot. */
    public fun observeFileNodes(): Flow<List<FileNode>>

    /** Observes cached storage quota objects. */
    public fun observeQuotas(): Flow<List<FileQuota>>

    /** Refreshes all primary and shared FileNodes plus quota data. */
    public suspend fun refresh(): AppResult<Unit>

    /** Creates a real blob-less folder under [parent], or at root when null. */
    public suspend fun createFolder(name: String, parent: FileNodeKey?): AppResult<FileNode>

    /** Reads [source], uploads its bytes, and creates a FileNode under [parent]. */
    public suspend fun uploadFile(
        source: FileUploadSource,
        parent: FileNodeKey?,
    ): AppResult<FileNode>

    /** Renames [node]. */
    public suspend fun renameFile(node: FileNodeKey, name: String): AppResult<Unit>

    /** Moves [node] under [parent], or to its owning account root when null. */
    public suspend fun moveFile(node: FileNodeKey, parent: FileNodeKey?): AppResult<Unit>

    /** Deletes nodes grouped by their owning JMAP account. */
    public suspend fun deleteFiles(nodes: List<FileNodeKey>): AppResult<Unit>

    /** Downloads [node] from its owning account. */
    public suspend fun downloadFile(node: FileNodeKey): AppResult<DownloadedFile>

    /** Fetches the current principal directory for the share picker. */
    public suspend fun getPrincipals(): AppResult<List<FilePrincipal>>

    /** Adds, updates, or revokes [principalId]'s rights on [node]. */
    public suspend fun setShare(
        node: FileNodeKey,
        principalId: String,
        rights: FileNodeRights?,
    ): AppResult<Unit>
}
