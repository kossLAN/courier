package dev.kosslan.mail.feature.settings

import dev.kosslan.mail.core.data.security.SecurityEncryption

internal fun AccountSecurityError.messageResource(): Int = when (this) {
    AccountSecurityError.LOAD -> R.string.security_error_load
    AccountSecurityError.PASSWORD_INVALID -> R.string.security_error_password
    AccountSecurityError.TOTP_INVALID -> R.string.security_error_totp
    AccountSecurityError.CREDENTIAL_INVALID -> R.string.security_error_credential
    AccountSecurityError.OPERATION -> R.string.security_error_operation
}

internal fun SecurityEncryption.labelResource(): Int = when (this) {
    SecurityEncryption.DISABLED -> R.string.security_encryption_disabled
    SecurityEncryption.AES_128 -> R.string.security_encryption_aes_128
    SecurityEncryption.AES_256 -> R.string.security_encryption_aes_256
}
