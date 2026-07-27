package dev.kosslan.mail.core.data.files

import dev.kosslan.mail.core.jmap.FileApi
import dev.kosslan.mail.core.jmap.FileNodeDto
import dev.kosslan.mail.core.jmap.FileNodeRightsDto
import dev.kosslan.mail.core.jmap.PrincipalDto
import dev.kosslan.mail.core.jmap.QuotaDto

internal interface FileRemoteDataSource {
    val primaryAccountId: String

    val supportsSharing: Boolean

    suspend fun getAllFileNodes(): List<FileNodeDto>

    suspend fun getQuotas(): List<QuotaDto>

    suspend fun createFolder(name: String, parentId: String?, accountId: String): FileNodeDto

    suspend fun uploadFile(
        bytes: ByteArray,
        name: String,
        type: String,
        parentId: String?,
        accountId: String,
    ): FileNodeDto

    suspend fun renameFile(id: String, name: String, accountId: String)

    suspend fun moveFile(id: String, parentId: String?, accountId: String)

    suspend fun deleteFiles(ids: List<String>, accountId: String)

    suspend fun downloadFile(node: FileNodeDto): ByteArray

    suspend fun getPrincipals(): List<PrincipalDto>

    suspend fun setShare(
        id: String,
        principalId: String,
        rights: FileNodeRightsDto?,
        accountId: String,
    )
}

internal class JmapFileRemoteDataSource(private val api: FileApi) : FileRemoteDataSource {
    override val primaryAccountId: String
        get() = api.primaryAccountId

    override val supportsSharing: Boolean
        get() = api.supportsSharing

    override suspend fun getAllFileNodes(): List<FileNodeDto> = api.getAllFileNodesAcrossAccounts()

    override suspend fun getQuotas(): List<QuotaDto> = api.getQuotas()

    override suspend fun createFolder(
        name: String,
        parentId: String?,
        accountId: String,
    ): FileNodeDto = api.createFolder(name, parentId, accountId)

    override suspend fun uploadFile(
        bytes: ByteArray,
        name: String,
        type: String,
        parentId: String?,
        accountId: String,
    ): FileNodeDto = api.uploadFileNode(bytes, name, type, parentId, accountId)

    override suspend fun renameFile(id: String, name: String, accountId: String) {
        api.updateFileNode(id = id, name = name, accountId = accountId)
    }

    override suspend fun moveFile(id: String, parentId: String?, accountId: String) {
        api.moveFileNode(id, parentId, accountId)
    }

    override suspend fun deleteFiles(ids: List<String>, accountId: String) {
        api.deleteFileNodes(ids, accountId)
    }

    override suspend fun downloadFile(node: FileNodeDto): ByteArray = api.downloadFileNode(node)

    override suspend fun getPrincipals(): List<PrincipalDto> = api.getPrincipals()

    override suspend fun setShare(
        id: String,
        principalId: String,
        rights: FileNodeRightsDto?,
        accountId: String,
    ) {
        api.setFileNodeShare(id, principalId, rights, accountId)
    }
}
