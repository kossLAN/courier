package dev.kosslan.mail.core.data.compose

import dev.kosslan.mail.core.database.AccountMailStore
import dev.kosslan.mail.core.database.StoredAddress
import dev.kosslan.mail.core.database.StoredEmailTemplate
import dev.kosslan.mail.core.database.StoredIdentity
import dev.kosslan.mail.core.model.EmailAddress
import dev.kosslan.mail.core.model.EmailTemplate
import dev.kosslan.mail.core.model.MailIdentity
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

internal interface IdentityStorage {
    val identities: Flow<List<MailIdentity>>

    suspend fun current(): List<MailIdentity>

    suspend fun replace(identities: List<MailIdentity>)
}

internal class DatabaseIdentityStorage(private val store: AccountMailStore) : IdentityStorage {
    override val identities: Flow<List<MailIdentity>> =
        store.observeIdentities().map { identities -> identities.map(StoredIdentity::toDomain) }

    override suspend fun current(): List<MailIdentity> = identities.first()

    override suspend fun replace(identities: List<MailIdentity>) {
        store.replaceIdentities(identities.map(MailIdentity::toStored))
    }
}

internal interface TemplateStorage {
    val templates: Flow<List<EmailTemplate>>

    suspend fun current(): List<EmailTemplate>

    suspend fun save(template: EmailTemplate)

    suspend fun delete(id: String)
}

internal class DatabaseTemplateStorage(private val store: AccountMailStore) : TemplateStorage {
    override val templates: Flow<List<EmailTemplate>> =
        store
            .observeEmailTemplates()
            .map { templates -> templates.map(StoredEmailTemplate::toDomain) }

    override suspend fun current(): List<EmailTemplate> = templates.first()

    override suspend fun save(template: EmailTemplate) {
        store.upsertEmailTemplate(template.toStored())
    }

    override suspend fun delete(id: String) {
        store.deleteEmailTemplate(id)
    }
}

private fun MailIdentity.toStored(): StoredIdentity = StoredIdentity(
    id = id,
    name = name,
    email = email,
    replyTo = replyTo.map(EmailAddress::toStored),
    bcc = bcc.map(EmailAddress::toStored),
    textSignature = textSignature,
    htmlSignature = htmlSignature,
    mayDelete = mayDelete,
)

private fun StoredIdentity.toDomain(): MailIdentity = MailIdentity(
    id = id,
    name = name,
    email = email,
    replyTo = replyTo.map(StoredAddress::toDomain),
    bcc = bcc.map(StoredAddress::toDomain),
    textSignature = textSignature,
    htmlSignature = htmlSignature,
    mayDelete = mayDelete,
)

private fun EmailTemplate.toStored(): StoredEmailTemplate = StoredEmailTemplate(
    id = id,
    name = name,
    subject = subject,
    body = body,
    category = category,
    isFavorite = isFavorite,
    createdAtEpochMillis = createdAt.toEpochMilli(),
    updatedAtEpochMillis = updatedAt.toEpochMilli(),
)

private fun StoredEmailTemplate.toDomain(): EmailTemplate = EmailTemplate(
    id = id,
    name = name,
    subject = subject,
    body = body,
    category = category,
    isFavorite = isFavorite,
    createdAt = Instant.ofEpochMilli(createdAtEpochMillis),
    updatedAt = Instant.ofEpochMilli(updatedAtEpochMillis),
)

private fun EmailAddress.toStored(): StoredAddress = StoredAddress(name, email)

private fun StoredAddress.toDomain(): EmailAddress = EmailAddress(name, email)
