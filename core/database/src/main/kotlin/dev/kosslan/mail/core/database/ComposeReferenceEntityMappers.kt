package dev.kosslan.mail.core.database

internal fun StoredIdentity.toEntity(): IdentityEntity = IdentityEntity(
    id = id,
    name = name,
    email = email,
    replyToJson = replyTo.toAddressJson(),
    bccJson = bcc.toAddressJson(),
    textSignature = textSignature,
    htmlSignature = htmlSignature,
    mayDelete = mayDelete,
)

internal fun IdentityEntity.toStored(): StoredIdentity = StoredIdentity(
    id = id,
    name = name,
    email = email,
    replyTo = replyToJson.toStoredAddresses(),
    bcc = bccJson.toStoredAddresses(),
    textSignature = textSignature,
    htmlSignature = htmlSignature,
    mayDelete = mayDelete,
)

internal fun StoredEmailTemplate.toEntity(): EmailTemplateEntity = EmailTemplateEntity(
    id = id,
    name = name,
    subject = subject,
    body = body,
    category = category,
    isFavorite = isFavorite,
    createdAtEpochMillis = createdAtEpochMillis,
    updatedAtEpochMillis = updatedAtEpochMillis,
)

internal fun EmailTemplateEntity.toStored(): StoredEmailTemplate = StoredEmailTemplate(
    id = id,
    name = name,
    subject = subject,
    body = body,
    category = category,
    isFavorite = isFavorite,
    createdAtEpochMillis = createdAtEpochMillis,
    updatedAtEpochMillis = updatedAtEpochMillis,
)
