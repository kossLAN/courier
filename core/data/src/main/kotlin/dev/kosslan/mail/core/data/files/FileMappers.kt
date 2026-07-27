package dev.kosslan.mail.core.data.files

import dev.kosslan.mail.core.database.StoredFileNode
import dev.kosslan.mail.core.database.StoredFileQuota
import dev.kosslan.mail.core.jmap.FileNodeDto
import dev.kosslan.mail.core.jmap.FileNodeRightsDto
import dev.kosslan.mail.core.jmap.PrincipalDto
import dev.kosslan.mail.core.jmap.QuotaDto
import dev.kosslan.mail.core.model.FileNode
import dev.kosslan.mail.core.model.FileNodeKey
import dev.kosslan.mail.core.model.FileNodeRights
import dev.kosslan.mail.core.model.FilePrincipal
import dev.kosslan.mail.core.model.FileQuota
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

private val json = Json { ignoreUnknownKeys = true }
private val rightsMapSerializer = MapSerializer(String.serializer(), FileNodeRightsDto.serializer())

internal fun FileNodeDto.toStored(): StoredFileNode {
    val owner = requireNotNull(accountId) { "FileNode is missing its owning account" }
    return StoredFileNode(
        accountId = owner,
        id = id.removeOwnerPrefix(owner),
        parentId = parentId?.removeOwnerPrefix(owner),
        name = name,
        type = type,
        blobId = blobId,
        size = size,
        created = created,
        updated = updated,
        myRightsJson =
            myRights?.let {
                json.encodeToString(FileNodeRightsDto.serializer(), it)
            } ?: "null",
        shareWithJson = json.encodeToString(rightsMapSerializer, shareWith.orEmpty()),
        isShared = isShared,
        accountName = accountName,
    )
}

internal fun StoredFileNode.toDomain(): FileNode = FileNode(
    key = FileNodeKey(accountId, id),
    name = name,
    parent = parentId?.let { FileNodeKey(accountId, it) },
    type = type,
    blobId = blobId,
    size = size,
    created = created,
    updated = updated,
    myRights =
        myRightsJson
            .takeUnless { it == "null" }
            ?.let { json.decodeFromString(FileNodeRightsDto.serializer(), it).toDomain() },
    shareWith =
        json
            .decodeFromString(rightsMapSerializer, shareWithJson)
            .mapValues { (_, rights) -> rights.toDomain() },
    isShared = isShared,
    accountName = accountName,
)

internal fun FileNode.toDto(): FileNodeDto = FileNodeDto(
    id = key.id,
    name = name,
    parentId = parent?.id,
    type = type,
    blobId = blobId,
    size = size,
    created = created,
    updated = updated,
    myRights = myRights?.toDto(),
    shareWith = shareWith.mapValues { (_, rights) -> rights.toDto() },
    isShared = isShared,
    accountId = key.accountId,
    accountName = accountName,
)

internal fun FileNodeRightsDto.toDomain(): FileNodeRights = FileNodeRights(
    mayRead = mayRead,
    mayAddChildren = mayAddChildren,
    mayRename = mayRename,
    mayDelete = mayDelete,
    mayModifyContent = mayModifyContent,
    mayShare = mayShare,
)

internal fun FileNodeRights.toDto(): FileNodeRightsDto = FileNodeRightsDto(
    mayRead = mayRead,
    mayAddChildren = mayAddChildren,
    mayRename = mayRename,
    mayDelete = mayDelete,
    mayModifyContent = mayModifyContent,
    mayShare = mayShare,
)

internal fun PrincipalDto.toDomain(): FilePrincipal = FilePrincipal(
    id = id,
    type = type,
    name = name,
    description = description,
    email = email,
)

internal fun QuotaDto.toStored(accountId: String): StoredFileQuota = StoredFileQuota(
    accountId = accountId,
    id = id,
    resourceType = resourceType,
    used = used,
    hardLimit = hardLimit,
    scope = scope,
    name = name,
    description = description,
)

internal fun StoredFileQuota.toDomain(): FileQuota = FileQuota(
    accountId = accountId,
    id = id,
    resourceType = resourceType,
    used = used,
    hardLimit = hardLimit,
    scope = scope,
    name = name,
    description = description,
)

private fun String.removeOwnerPrefix(accountId: String): String = removePrefix("$accountId:")
