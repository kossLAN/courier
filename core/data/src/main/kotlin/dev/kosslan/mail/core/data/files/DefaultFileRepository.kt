package dev.kosslan.mail.core.data.files

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.compose.AttachmentContentReader
import dev.kosslan.mail.core.data.mail.mailResult
import dev.kosslan.mail.core.model.FileNode
import dev.kosslan.mail.core.model.FileNodeKey
import dev.kosslan.mail.core.model.FileNodeRights
import dev.kosslan.mail.core.model.FilePrincipal
import dev.kosslan.mail.core.model.FileQuota
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

@Suppress("TooManyFunctions") // Cohesive Files CRUD boundary.
internal class DefaultFileRepository(
    private val storage: FileStorage,
    private val remote: FileRemoteDataSource,
    private val contentReader: AttachmentContentReader,
) : FileRepository {
    override val supportsSharing: Boolean
        get() = remote.supportsSharing

    override fun observeFileNodes(): Flow<List<FileNode>> =
        storage.observeNodes().map { nodes -> nodes.map { it.toDomain() } }

    override fun observeQuotas(): Flow<List<FileQuota>> =
        storage.observeQuotas().map { quotas -> quotas.map { it.toDomain() } }

    override suspend fun refresh(): AppResult<Unit> = mailResult {
        refreshSnapshot()
    }

    override suspend fun createFolder(name: String, parent: FileNodeKey?): AppResult<FileNode> =
        mailResult {
            val cleanName = name.trim()
            require(cleanName.isNotEmpty()) { "Folder name is required" }
            val accountId = parent?.accountId ?: remote.primaryAccountId
            val created = remote.createFolder(cleanName, parent?.id, accountId)
            val stored = created.toStored()
            storage.upsertNode(stored)
            stored.toDomain()
        }

    override suspend fun uploadFile(
        source: FileUploadSource,
        parent: FileNodeKey?,
    ): AppResult<FileNode> {
        val cleanName = source.name.trim()
        val read = contentReader.read(source.contentUri)
        return if (cleanName.isEmpty()) {
            AppResult.Failure(
                dev.kosslan.mail.core.common.AppError.Protocol("File name is required"),
            )
        } else {
            when (read) {
                is AppResult.Failure -> read

                is AppResult.Success ->
                    uploadBytes(
                        bytes = read.value,
                        name = cleanName,
                        type = source.type,
                        parent = parent,
                    )
            }
        }
    }

    private suspend fun uploadBytes(
        bytes: ByteArray,
        name: String,
        type: String,
        parent: FileNodeKey?,
    ): AppResult<FileNode> = mailResult {
        val accountId = parent?.accountId ?: remote.primaryAccountId
        val created =
            remote.uploadFile(
                bytes = bytes,
                name = name,
                type = type,
                parentId = parent?.id,
                accountId = accountId,
            )
        val stored = created.toStored()
        storage.upsertNode(stored)
        stored.toDomain()
    }

    override suspend fun renameFile(node: FileNodeKey, name: String): AppResult<Unit> = mailResult {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "File name is required" }
        remote.renameFile(node.id, cleanName, node.accountId)
        val current = cachedNode(node)
        storage.upsertNode(current.copy(name = cleanName).toStored())
    }

    override suspend fun moveFile(node: FileNodeKey, parent: FileNodeKey?): AppResult<Unit> =
        mailResult {
            require(parent == null || parent.accountId == node.accountId) {
                "Files cannot move between JMAP accounts"
            }
            remote.moveFile(node.id, parent?.id, node.accountId)
            val current = cachedNode(node)
            storage.upsertNode(current.copy(parent = parent).toStored())
        }

    override suspend fun deleteFiles(nodes: List<FileNodeKey>): AppResult<Unit> = mailResult {
        nodes.groupBy(FileNodeKey::accountId).forEach { (accountId, accountNodes) ->
            val ids = accountNodes.map(FileNodeKey::id)
            remote.deleteFiles(ids, accountId)
            storage.deleteNodes(accountId, ids.toSet())
        }
    }

    override suspend fun downloadFile(node: FileNodeKey): AppResult<DownloadedFile> = mailResult {
        val cached = cachedNode(node)
        require(!cached.isFolder) { "Folders cannot be downloaded" }
        DownloadedFile(
            name = cached.name,
            type = cached.type,
            bytes = remote.downloadFile(cached.toDto()),
        )
    }

    override suspend fun getPrincipals(): AppResult<List<FilePrincipal>> = mailResult {
        remote.getPrincipals().map { it.toDomain() }
    }

    override suspend fun setShare(
        node: FileNodeKey,
        principalId: String,
        rights: FileNodeRights?,
    ): AppResult<Unit> = mailResult {
        remote.setShare(node.id, principalId, rights?.toDto(), node.accountId)
        refreshSnapshot()
    }

    private suspend fun refreshSnapshot() {
        val nodes = remote.getAllFileNodes().map { it.toStored() }
        storage.replaceNodes(nodes)
        val accountId = remote.primaryAccountId
        storage.replaceQuotas(accountId, remote.getQuotas().map { it.toStored(accountId) })
    }

    private suspend fun cachedNode(key: FileNodeKey): FileNode = observeFileNodes()
        .first()
        .firstOrNull { it.key == key }
        ?: error("FileNode is not cached")
}

private fun FileNode.toStored() = toDto().toStored()
