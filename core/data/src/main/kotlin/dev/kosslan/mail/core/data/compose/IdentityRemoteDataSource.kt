package dev.kosslan.mail.core.data.compose

import dev.kosslan.mail.core.jmap.EmailAddressDto
import dev.kosslan.mail.core.jmap.IdentityApi
import dev.kosslan.mail.core.jmap.IdentityCreate
import dev.kosslan.mail.core.jmap.IdentityDto
import dev.kosslan.mail.core.jmap.IdentityPatch
import dev.kosslan.mail.core.jmap.ProtocolException
import dev.kosslan.mail.core.model.EmailAddress
import dev.kosslan.mail.core.model.MailIdentity

internal interface IdentityRemoteDataSource {
    suspend fun get(): List<MailIdentity>

    suspend fun create(identity: MailIdentity): MailIdentity

    suspend fun update(identity: MailIdentity)

    suspend fun delete(id: String)
}

internal object UnavailableIdentityRemoteDataSource : IdentityRemoteDataSource {
    override suspend fun get(): List<MailIdentity> = unavailable()

    override suspend fun create(identity: MailIdentity): MailIdentity = unavailable()

    override suspend fun update(identity: MailIdentity): Unit = unavailable()

    override suspend fun delete(id: String): Unit = unavailable()

    private fun unavailable(): Nothing =
        throw ProtocolException("Identity data source is unavailable")
}

internal class JmapIdentityRemoteDataSource(private val api: IdentityApi) :
    IdentityRemoteDataSource {
    override suspend fun get(): List<MailIdentity> = api.getIdentities().map(IdentityDto::toDomain)

    override suspend fun create(identity: MailIdentity): MailIdentity =
        api.createIdentity(identity.toCreate()).toDomain()

    override suspend fun update(identity: MailIdentity) {
        api.updateIdentity(identity.id, identity.toPatch())
    }

    override suspend fun delete(id: String) {
        api.deleteIdentity(id)
    }
}

private fun IdentityDto.toDomain(): MailIdentity = MailIdentity(
    id = id,
    name = name,
    email = email,
    replyTo = replyTo.orEmpty().map(EmailAddressDto::toDomain),
    bcc = bcc.orEmpty().map(EmailAddressDto::toDomain),
    textSignature = textSignature,
    htmlSignature = htmlSignature,
    mayDelete = mayDelete,
)

private fun MailIdentity.toCreate(): IdentityCreate = IdentityCreate(
    name = name,
    email = email,
    replyTo = replyTo.map(EmailAddress::toDto),
    bcc = bcc.map(EmailAddress::toDto),
    textSignature = textSignature,
    htmlSignature = htmlSignature,
)

private fun MailIdentity.toPatch(): IdentityPatch = IdentityPatch(
    name = name,
    email = email,
    replyTo = replyTo.map(EmailAddress::toDto),
    bcc = bcc.map(EmailAddress::toDto),
    textSignature = textSignature,
    htmlSignature = htmlSignature,
)

private fun EmailAddress.toDto(): EmailAddressDto = EmailAddressDto(name, email)

private fun EmailAddressDto.toDomain(): EmailAddress = EmailAddress(name, email)
