package dev.kosslan.mail.feature.settings

import dev.kosslan.mail.core.common.TotpEnrollment
import dev.kosslan.mail.core.data.security.CreatedSecurityCredential
import dev.kosslan.mail.core.data.security.SecurityCredential
import dev.kosslan.mail.core.data.security.SecurityCredentialKind
import dev.kosslan.mail.core.data.security.SecurityEncryption

internal data class CreatedSecurityUi(
    val kind: SecurityCredentialKind,
    val credential: CreatedSecurityCredential,
)

internal data class AccountSecurityUiState(
    val accountId: String? = null,
    val isSupported: Boolean = true,
    val isPasswordAuthentication: Boolean = false,
    val username: String = "",
    val isLoading: Boolean = false,
    val isBusy: Boolean = false,
    val totpEnabled: Boolean = false,
    val appPasswords: List<SecurityCredential> = emptyList(),
    val apiKeys: List<SecurityCredential> = emptyList(),
    val displayName: String = "",
    val encryption: SecurityEncryption = SecurityEncryption.DISABLED,
    val currentPassword: String = "",
    val newPassword: String = "",
    val confirmPassword: String = "",
    val totpEnrollment: TotpEnrollment? = null,
    val totpCode: String = "",
    val credentialDescription: String = "",
    val credentialExpiresAt: String = "",
    val credentialAllowedIps: String = "",
    val createdCredential: CreatedSecurityCredential? = null,
    val createdCredentialKind: SecurityCredentialKind? = null,
    val pendingRemovalKind: SecurityCredentialKind? = null,
    val pendingRemovalId: String? = null,
    val error: AccountSecurityError? = null,
)

internal enum class AccountSecurityError {
    LOAD,
    PASSWORD_INVALID,
    TOTP_INVALID,
    CREDENTIAL_INVALID,
    OPERATION,
}

internal sealed interface AccountSecurityAction {
    data class AccountChanged(val accountId: String) : AccountSecurityAction

    data class CurrentPasswordChanged(val value: String) : AccountSecurityAction

    data class NewPasswordChanged(val value: String) : AccountSecurityAction

    data class ConfirmPasswordChanged(val value: String) : AccountSecurityAction

    data object ChangePassword : AccountSecurityAction

    data class DisplayNameChanged(val value: String) : AccountSecurityAction

    data object SaveDisplayName : AccountSecurityAction

    data object StartTotpEnrollment : AccountSecurityAction

    data class TotpCodeChanged(val value: String) : AccountSecurityAction

    data object EnableTotp : AccountSecurityAction

    data object DisableTotp : AccountSecurityAction

    data class CredentialDescriptionChanged(val value: String) : AccountSecurityAction

    data class CredentialExpiresAtChanged(val value: String) : AccountSecurityAction

    data class CredentialAllowedIpsChanged(val value: String) : AccountSecurityAction

    data class CreateCredential(val kind: SecurityCredentialKind) : AccountSecurityAction

    data class RequestCredentialRemoval(
        val kind: SecurityCredentialKind,
        val credentialId: String,
    ) : AccountSecurityAction

    data object ConfirmCredentialRemoval : AccountSecurityAction

    data object CancelCredentialRemoval : AccountSecurityAction

    data object DismissCreatedCredential : AccountSecurityAction

    data object DismissError : AccountSecurityAction
}

internal enum class AccountSecurityEffect {
    PASSWORD_CHANGED,
    DISPLAY_NAME_CHANGED,
    TOTP_CHANGED,
    CREDENTIAL_REMOVED,
}
