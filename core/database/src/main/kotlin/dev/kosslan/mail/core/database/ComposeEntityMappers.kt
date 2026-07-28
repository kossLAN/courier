package dev.kosslan.mail.core.database

import org.json.JSONArray
import org.json.JSONObject

internal fun StoredDraft.toEntity(): DraftEntity = DraftEntity(
    id = id,
    composeMode = composeMode.name,
    bodyFormat = bodyFormat.name,
    identityId = identityId,
    fromJson = from?.toJsonObject()?.toString(),
    toJson = to.toAddressJson(),
    ccJson = cc.toAddressJson(),
    bccJson = bcc.toAddressJson(),
    subject = subject,
    htmlBody = htmlBody,
    textBody = textBody,
    attachmentsJson = attachments.toAttachmentJson(),
    inReplyTo = inReplyTo,
    referenceHeader = references,
    sourceEmailId = sourceEmailId,
    createdAtEpochMillis = createdAtEpochMillis,
    updatedAtEpochMillis = updatedAtEpochMillis,
    pendingSendAtEpochMillis = pendingSendAtEpochMillis,
)

internal fun DraftEntity.toStored(): StoredDraft = StoredDraft(
    id = id,
    composeMode = StoredComposeMode.valueOf(composeMode),
    bodyFormat = StoredBodyFormat.valueOf(bodyFormat),
    identityId = identityId,
    from = fromJson?.let(::JSONObject)?.toStoredAddress(),
    to = toJson.toStoredAddresses(),
    cc = ccJson.toStoredAddresses(),
    bcc = bccJson.toStoredAddresses(),
    subject = subject,
    htmlBody = htmlBody,
    textBody = textBody,
    attachments = attachmentsJson.toStoredAttachments(),
    inReplyTo = inReplyTo,
    references = referenceHeader,
    sourceEmailId = sourceEmailId,
    createdAtEpochMillis = createdAtEpochMillis,
    updatedAtEpochMillis = updatedAtEpochMillis,
    pendingSendAtEpochMillis = pendingSendAtEpochMillis,
)

internal fun StoredAddress.toJsonObject(): JSONObject = JSONObject()
    .put("name", name)
    .put("email", email)

internal fun List<StoredAddress>.toAddressJson(): String = JSONArray().apply {
    forEach { address -> put(address.toJsonObject()) }
}.toString()

internal fun String.toStoredAddresses(): List<StoredAddress> {
    val array = JSONArray(this)
    return List(array.length()) { index -> array.getJSONObject(index).toStoredAddress() }
}

private fun JSONObject.toStoredAddress(): StoredAddress =
    StoredAddress(name = nullableString("name"), email = getString("email"))

private fun List<StoredDraftAttachment>.toAttachmentJson(): String = JSONArray().apply {
    forEach { attachment ->
        put(
            JSONObject()
                .put("id", attachment.id)
                .put("contentUri", attachment.contentUri)
                .put("blobId", attachment.blobId)
                .put("type", attachment.type)
                .put("name", attachment.name)
                .put("size", attachment.size)
                .put("disposition", attachment.disposition)
                .put("contentId", attachment.contentId),
        )
    }
}.toString()

private fun String.toStoredAttachments(): List<StoredDraftAttachment> {
    val array = JSONArray(this)
    return List(array.length()) { index ->
        val value = array.getJSONObject(index)
        StoredDraftAttachment(
            id = value.getString("id"),
            contentUri = value.nullableString("contentUri"),
            blobId = value.nullableString("blobId"),
            type = value.getString("type"),
            name = value.getString("name"),
            size = if (value.isNull("size")) null else value.getLong("size"),
            disposition = value.getString("disposition"),
            contentId = value.nullableString("contentId"),
        )
    }
}

private fun JSONObject.nullableString(key: String): String? =
    if (isNull(key)) null else getString(key)
