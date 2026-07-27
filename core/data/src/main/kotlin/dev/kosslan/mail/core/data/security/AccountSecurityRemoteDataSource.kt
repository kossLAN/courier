package dev.kosslan.mail.core.data.security

import dev.kosslan.mail.core.jmap.AccountCredentialInfo
import dev.kosslan.mail.core.jmap.AccountCredentialInput
import dev.kosslan.mail.core.jmap.AccountCredentialKind
import dev.kosslan.mail.core.jmap.AccountSecurityApi
import dev.kosslan.mail.core.jmap.AccountSecurityOverview
import dev.kosslan.mail.core.jmap.CreatedAccountCredential

internal interface AccountSecurityRemoteDataSource {
    val isSupported: Boolean

    val isPasswordAuthentication: Boolean

    val username: String

    suspend fun overview(): AccountSecurityOverview

    suspend fun changePassword(currentPassword: String, newPassword: String)

    suspend fun updateDisplayName(displayName: String)

    suspend fun enableTotp(currentPassword: String, otpUrl: String, code: String)

    suspend fun disableTotp(currentPassword: String)

    suspend fun createCredential(
        kind: AccountCredentialKind,
        input: AccountCredentialInput,
    ): CreatedAccountCredential

    suspend fun removeCredential(kind: AccountCredentialKind, credentialId: String)
}

internal class JmapAccountSecurityRemoteDataSource(
    private val api: AccountSecurityApi,
    override val isPasswordAuthentication: Boolean,
    override val username: String,
) : AccountSecurityRemoteDataSource {
    override val isSupported: Boolean
        get() = api.isSupported

    override suspend fun overview(): AccountSecurityOverview = api.getOverview()

    override suspend fun changePassword(currentPassword: String, newPassword: String) {
        api.changePassword(currentPassword, newPassword)
    }

    override suspend fun updateDisplayName(displayName: String) {
        api.updateDisplayName(displayName)
    }

    override suspend fun enableTotp(currentPassword: String, otpUrl: String, code: String) {
        api.enableTotp(currentPassword, otpUrl, code)
    }

    override suspend fun disableTotp(currentPassword: String) {
        api.disableTotp(currentPassword)
    }

    override suspend fun createCredential(
        kind: AccountCredentialKind,
        input: AccountCredentialInput,
    ): CreatedAccountCredential = api.createCredential(kind, input)

    override suspend fun removeCredential(kind: AccountCredentialKind, credentialId: String) {
        api.removeCredential(kind, credentialId)
    }
}

internal fun AccountCredentialInfo.toDomain(): SecurityCredential =
    SecurityCredential(id, description, createdAt, expiresAt, allowedIps)
