package dev.kosslan.mail.core.database

internal fun FileNodeEntity.toStored(): StoredFileNode = StoredFileNode(
    accountId = accountId,
    id = id,
    parentId = parentId,
    name = name,
    type = type,
    blobId = blobId,
    size = size,
    created = created,
    updated = updated,
    myRightsJson = myRightsJson,
    shareWithJson = shareWithJson,
    isShared = isShared,
    accountName = accountName,
)

internal fun StoredFileNode.toEntity(): FileNodeEntity = FileNodeEntity(
    accountId = accountId,
    id = id,
    parentId = parentId,
    name = name,
    type = type,
    blobId = blobId,
    size = size,
    created = created,
    updated = updated,
    myRightsJson = myRightsJson,
    shareWithJson = shareWithJson,
    isShared = isShared,
    accountName = accountName,
)

internal fun FileQuotaEntity.toStored(): StoredFileQuota = StoredFileQuota(
    accountId = accountId,
    id = id,
    resourceType = resourceType,
    used = used,
    hardLimit = hardLimit,
    scope = scope,
    name = name,
    description = description,
)

internal fun StoredFileQuota.toEntity(): FileQuotaEntity = FileQuotaEntity(
    accountId = accountId,
    id = id,
    resourceType = resourceType,
    used = used,
    hardLimit = hardLimit,
    scope = scope,
    name = name,
    description = description,
)
