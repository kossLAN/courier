package dev.kosslan.mail.core.database

internal fun StoredOutboxOperation.toEntity(): OutboxOperationEntity = OutboxOperationEntity(
    id = id,
    emailId = emailId,
    kind = kind.name,
    valuesJson = values.toJson(),
    createdAtEpochMillis = createdAtEpochMillis,
    attempts = attempts,
    lastError = lastError,
)

internal fun OutboxOperationEntity.toStored(): StoredOutboxOperation = StoredOutboxOperation(
    id = id,
    emailId = emailId,
    kind = StoredOutboxKind.valueOf(kind),
    values = valuesJson.fromJson().toSet(),
    createdAtEpochMillis = createdAtEpochMillis,
    attempts = attempts,
    lastError = lastError,
)
