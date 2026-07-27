package dev.kosslan.mail.core.data.files

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.compose.AttachmentContentReader
import dev.kosslan.mail.core.database.StoredFileNode
import dev.kosslan.mail.core.database.StoredFileQuota
import dev.kosslan.mail.core.jmap.FileNodeDto
import dev.kosslan.mail.core.jmap.FileNodeRightsDto
import dev.kosslan.mail.core.jmap.NetworkException
import dev.kosslan.mail.core.jmap.PrincipalDto
import dev.kosslan.mail.core.jmap.QuotaDto
import dev.kosslan.mail.core.model.FileNodeKey
import dev.kosslan.mail.core.model.FileNodeRights
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DefaultFileRepositoryTest {
    @Test
    fun `refresh caches primary and shared hierarchy plus quota`() = runTest {
        val remote =
            FakeFileRemote(
                nodes =
                    listOf(
                        file("folder", "Docs", blobId = null),
                        file(
                            "acc-2:child",
                            "inside.txt",
                            accountId = "acc-2",
                            parentId = "acc-2:folder",
                            isShared = true,
                        ),
                    ),
                quotas = listOf(QuotaDto("q1", "octets", 25, 100)),
            )
        val repository = repository(remote = remote)

        assertTrue(repository.refresh() is AppResult.Success)

        val nodes = repository.observeFileNodes().first()
        assertEquals(
            FileNodeKey("acc-2", "folder"),
            nodes.single {
                it.name == "inside.txt"
            }.parent,
        )
        assertEquals(0.25f, repository.observeQuotas().first().single().usedFraction)
    }

    @Test
    fun `create folder sends no blob and appends cached container`() = runTest {
        val remote = FakeFileRemote()
        val repository = repository(remote = remote)

        val result = repository.createFolder("Docs", null)

        assertTrue(result is AppResult.Success)
        assertNull(remote.createdParentId)
        assertTrue(repository.observeFileNodes().first().single().isFolder)
    }

    @Test
    fun `upload reads selected URI and caches blob backed file`() = runTest {
        val remote = FakeFileRemote()
        val reader = AttachmentContentReader {
            assertEquals("content://document/1", it)
            AppResult.Success("hello".encodeToByteArray())
        }
        val repository = repository(remote = remote, reader = reader)

        val result =
            repository.uploadFile(
                FileUploadSource("content://document/1", "hello.txt", "text/plain"),
                null,
            )

        assertTrue(result is AppResult.Success)
        assertArrayEquals("hello".encodeToByteArray(), remote.uploadedBytes)
        assertEquals("blob-upload", repository.observeFileNodes().first().single().blobId)
    }

    @Test
    fun `download routes the cached owning account to the remote`() = runTest {
        val storage = FakeFileStorage()
        storage.replaceNodes(listOf(file("shared", "team.txt", accountId = "acc-2").toStored()))
        val remote = FakeFileRemote(downloaded = byteArrayOf(1, 2, 3))
        val repository = repository(storage, remote)

        val result = repository.downloadFile(FileNodeKey("acc-2", "shared"))

        assertTrue(result is AppResult.Success)
        assertEquals("acc-2", remote.downloadedAccountId)
        assertArrayEquals(byteArrayOf(1, 2, 3), (result as AppResult.Success).value.bytes)
    }

    @Test
    fun `sharing forwards rights and refreshes cached indicators`() = runTest {
        val storage = FakeFileStorage()
        storage.replaceNodes(listOf(file("folder", "Docs", blobId = null).toStored()))
        val remote = FakeFileRemote(nodes = listOf(file("folder", "Docs", blobId = null)))
        val repository = repository(storage, remote)
        val rights = FileNodeRights(mayRead = true)

        val result = repository.setShare(FileNodeKey("acc-1", "folder"), "p2", rights)

        assertTrue(result is AppResult.Success)
        assertEquals("p2", remote.sharedPrincipalId)
        assertTrue(remote.sharedRights?.mayRead == true)
        assertEquals(1, remote.listCalls)
    }

    @Test
    fun `primary list failure retains the offline snapshot`() = runTest {
        val storage = FakeFileStorage()
        storage.replaceNodes(listOf(file("cached", "Offline.txt").toStored()))
        val repository =
            repository(
                storage,
                FakeFileRemote(listFailure = NetworkException("offline")),
            )

        assertTrue(repository.refresh() is AppResult.Failure)
        assertEquals(listOf("Offline.txt"), repository.observeFileNodes().first().map { it.name })
    }

    private fun repository(
        storage: FakeFileStorage = FakeFileStorage(),
        remote: FakeFileRemote,
        reader: AttachmentContentReader =
            AttachmentContentReader { AppResult.Success(byteArrayOf()) },
    ): DefaultFileRepository = DefaultFileRepository(storage, remote, reader)
}

private class FakeFileStorage : FileStorage {
    private val nodes = MutableStateFlow<List<StoredFileNode>>(emptyList())
    private val quotas = MutableStateFlow<List<StoredFileQuota>>(emptyList())

    override fun observeNodes(): Flow<List<StoredFileNode>> = nodes

    override suspend fun replaceNodes(nodes: List<StoredFileNode>) {
        this.nodes.value = nodes
    }

    override suspend fun upsertNode(node: StoredFileNode) {
        nodes.value =
            nodes.value.filterNot { it.accountId == node.accountId && it.id == node.id } + node
    }

    override suspend fun deleteNodes(accountId: String, ids: Set<String>) {
        nodes.value = nodes.value.filterNot { it.accountId == accountId && it.id in ids }
    }

    override fun observeQuotas(): Flow<List<StoredFileQuota>> = quotas

    override suspend fun replaceQuotas(accountId: String, quotas: List<StoredFileQuota>) {
        this.quotas.value = this.quotas.value.filterNot { it.accountId == accountId } + quotas
    }
}

private class FakeFileRemote(
    var nodes: List<FileNodeDto> = emptyList(),
    var quotas: List<QuotaDto> = emptyList(),
    private val downloaded: ByteArray = byteArrayOf(),
    private val listFailure: Throwable? = null,
) : FileRemoteDataSource {
    override val primaryAccountId: String = "acc-1"
    override val supportsSharing: Boolean = true
    var createdParentId: String? = "unset"
    var uploadedBytes: ByteArray? = null
    var downloadedAccountId: String? = null
    var sharedPrincipalId: String? = null
    var sharedRights: FileNodeRightsDto? = null
    var listCalls: Int = 0

    override suspend fun getAllFileNodes(): List<FileNodeDto> {
        listCalls += 1
        listFailure?.let { throw it }
        return nodes
    }

    override suspend fun getQuotas(): List<QuotaDto> = quotas

    override suspend fun createFolder(
        name: String,
        parentId: String?,
        accountId: String,
    ): FileNodeDto {
        createdParentId = parentId
        return file("folder-new", name, accountId = accountId, parentId = parentId, blobId = null)
    }

    override suspend fun uploadFile(
        bytes: ByteArray,
        name: String,
        type: String,
        parentId: String?,
        accountId: String,
    ): FileNodeDto {
        uploadedBytes = bytes
        return file(
            "file-new",
            name,
            accountId = accountId,
            parentId = parentId,
            blobId = "blob-upload",
            type = type,
        )
    }

    override suspend fun renameFile(id: String, name: String, accountId: String) = Unit

    override suspend fun moveFile(id: String, parentId: String?, accountId: String) = Unit

    override suspend fun deleteFiles(ids: List<String>, accountId: String) = Unit

    override suspend fun downloadFile(node: FileNodeDto): ByteArray {
        downloadedAccountId = node.accountId
        return downloaded
    }

    override suspend fun getPrincipals(): List<PrincipalDto> = emptyList()

    override suspend fun setShare(
        id: String,
        principalId: String,
        rights: FileNodeRightsDto?,
        accountId: String,
    ) {
        sharedPrincipalId = principalId
        sharedRights = rights
    }
}

private fun file(
    id: String,
    name: String,
    accountId: String = "acc-1",
    parentId: String? = null,
    blobId: String? = "blob-$id",
    isShared: Boolean = false,
    type: String = "application/octet-stream",
): FileNodeDto = FileNodeDto(
    id = id,
    name = name,
    parentId = parentId,
    type = type,
    blobId = blobId,
    accountId = accountId,
    accountName = accountId,
    isShared = isShared,
)
