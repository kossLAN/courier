package dev.kosslan.mail.core.data.security

import dev.kosslan.mail.core.common.AppResult

/** Server-side encryption status shown in account security settings. */
public enum class SecurityEncryption {
    /** Stalwart reports no encryption at rest. */
    DISABLED,

    /** Stalwart reports AES-128 encryption at rest. */
    AES_128,

    /** Stalwart reports AES-256 encryption at rest. */
    AES_256,
}

/** Revocable credential category available in account security settings. */
public enum class SecurityCredentialKind {
    /** Password intended for another mail client. */
    APP_PASSWORD,

    /** Key intended for a script or management integration. */
    API_KEY,
}

/** Existing revocable account credential metadata; its secret is never readable. */
public data class SecurityCredential(
    public val id: String,
    public val description: String,
    public val createdAt: String?,
    public val expiresAt: String?,
    public val allowedIps: List<String>,
)

/** Editable fields used to create a revocable account credential. */
public data class NewSecurityCredential(
    public val description: String,
    public val expiresAt: String? = null,
    public val allowedIps: List<String> = emptyList(),
)

/** One-time credential secret returned immediately after creation. */
public data class CreatedSecurityCredential(public val id: String, public val secret: String)

/** Complete state for the capability-gated account security screen. */
public data class AccountSecurityState(
    public val totpEnabled: Boolean,
    public val appPasswords: List<SecurityCredential>,
    public val apiKeys: List<SecurityCredential>,
    public val displayName: String,
    public val encryption: SecurityEncryption,
)

/** Feature-facing boundary for Stalwart account security operations. */
public interface AccountSecurityRepository {
    /** Whether `urn:stalwart:jmap` is advertised by this session. */
    public val isSupported: Boolean

    /** Whether changing a password is applicable to this account's authentication. */
    public val isPasswordAuthentication: Boolean

    /** Authenticated username used to label TOTP and client configuration. */
    public val username: String

    /** Loads current TOTP, credential, display-name, and encryption state. */
    public suspend fun load(): AppResult<AccountSecurityState>

    /** Changes the server password and persists the replacement local credential. */
    public suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
    ): AppResult<Unit>

    /** Changes the display name stored in Stalwart account settings. */
    public suspend fun updateDisplayName(displayName: String): AppResult<Unit>

    /** Enables TOTP using the server-verified first authenticator code. */
    public suspend fun enableTotp(
        currentPassword: String,
        otpUrl: String,
        code: String,
    ): AppResult<Unit>

    /** Disables TOTP after password verification. */
    public suspend fun disableTotp(currentPassword: String): AppResult<Unit>

    /** Creates a credential and returns the secret that is shown exactly once. */
    public suspend fun createCredential(
        kind: SecurityCredentialKind,
        input: NewSecurityCredential,
    ): AppResult<CreatedSecurityCredential>

    /** Permanently revokes a credential. */
    public suspend fun removeCredential(
        kind: SecurityCredentialKind,
        credentialId: String,
    ): AppResult<Unit>
}
