package dev.kosslan.mail.core.data.security

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.mail.mailResult
import dev.kosslan.mail.core.jmap.AccountCredentialInput
import dev.kosslan.mail.core.jmap.AccountCredentialKind
import dev.kosslan.mail.core.jmap.AccountSecurityOverview
import dev.kosslan.mail.core.jmap.EncryptionAtRest

internal class DefaultAccountSecurityRepository(
    private val remote: AccountSecurityRemoteDataSource,
    private val persistPassword: suspend (String) -> AppResult<Unit> = {
        AppResult.Success(Unit)
    },
) : AccountSecurityRepository {
    override val isSupported: Boolean
        get() = remote.isSupported

    override val isPasswordAuthentication: Boolean
        get() = remote.isPasswordAuthentication

    override val username: String
        get() = remote.username

    override suspend fun load(): AppResult<AccountSecurityState> =
        supportedResult { remote.overview().toDomain() }

    override suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
    ): AppResult<Unit> {
        val changed =
            supportedResult {
                remote.changePassword(currentPassword, newPassword)
            }
        return when (changed) {
            is AppResult.Failure -> changed
            is AppResult.Success -> persistPassword(newPassword)
        }
    }

    override suspend fun updateDisplayName(displayName: String): AppResult<Unit> =
        supportedResult { remote.updateDisplayName(displayName) }

    override suspend fun enableTotp(
        currentPassword: String,
        otpUrl: String,
        code: String,
    ): AppResult<Unit> = supportedResult {
        remote.enableTotp(currentPassword, otpUrl, code)
    }

    override suspend fun disableTotp(currentPassword: String): AppResult<Unit> =
        supportedResult { remote.disableTotp(currentPassword) }

    override suspend fun createCredential(
        kind: SecurityCredentialKind,
        input: NewSecurityCredential,
    ): AppResult<CreatedSecurityCredential> = supportedResult {
        val created =
            remote.createCredential(
                kind.toWire(),
                AccountCredentialInput(
                    description = input.description,
                    expiresAt = input.expiresAt,
                    allowedIps = input.allowedIps,
                ),
            )
        CreatedSecurityCredential(created.id, created.secret)
    }

    override suspend fun removeCredential(
        kind: SecurityCredentialKind,
        credentialId: String,
    ): AppResult<Unit> = supportedResult {
        remote.removeCredential(kind.toWire(), credentialId)
    }

    private suspend fun <Value> supportedResult(block: suspend () -> Value): AppResult<Value> =
        if (isSupported) {
            mailResult(block)
        } else {
            AppResult.Failure(
                AppError.Method(
                    type = UNSUPPORTED_SECURITY_TYPE,
                    description = "Stalwart account security is unavailable",
                ),
            )
        }
}

private fun AccountSecurityOverview.toDomain(): AccountSecurityState = AccountSecurityState(
    totpEnabled = otpEnabled,
    appPasswords = appPasswords.map { it.toDomain() },
    apiKeys = apiKeys.map { it.toDomain() },
    displayName = displayName,
    encryption =
        when (encryptionAtRest) {
            EncryptionAtRest.DISABLED -> SecurityEncryption.DISABLED
            EncryptionAtRest.AES_128 -> SecurityEncryption.AES_128
            EncryptionAtRest.AES_256 -> SecurityEncryption.AES_256
        },
)

private fun SecurityCredentialKind.toWire(): AccountCredentialKind = when (this) {
    SecurityCredentialKind.APP_PASSWORD -> AccountCredentialKind.APP_PASSWORD
    SecurityCredentialKind.API_KEY -> AccountCredentialKind.API_KEY
}

private const val UNSUPPORTED_SECURITY_TYPE = "unsupported"
