package dev.kosslan.mail.core.model

/** Maximum number of accounts supported by the application. */
public const val MAX_ACCOUNTS: Int = 5

/**
 * Optional product surfaces advertised by one connected JMAP session.
 *
 * Mail and settings are always available. The remaining navigation
 * destinations must be hidden when their server capability is absent.
 *
 * @property calendars whether JSCalendar collections are available
 * @property contacts whether JSContact collections are available
 * @property files whether FileNode collections are available
 * @property filters whether Sieve or VacationResponse management is available
 * @property accountSecurity whether Stalwart account-security methods are available
 */
public data class AccountFeatureAvailability(
    public val calendars: Boolean = false,
    public val contacts: Boolean = false,
    public val files: Boolean = false,
    public val filters: Boolean = false,
    public val accountSecurity: Boolean = false,
)

/**
 * Non-secret account metadata safe for UI state and DataStore.
 *
 * @property id stable local account identifier
 * @property serverUrl normalized Stalwart server origin
 * @property username account login name
 * @property displayName user-facing account label
 * @property email primary email address
 * @property lastLoginAtEpochMillis most recent successful sign-in time
 * @property isConnected whether the current process restored a live session
 * @property hasError whether the last restoration or connection failed
 * @property errorMessage non-sensitive diagnostic summary
 * @property isDefault whether new global actions prefer this account
 */
public data class AccountSummary(
    public val id: String,
    public val serverUrl: String,
    public val username: String,
    public val displayName: String,
    public val email: String,
    public val lastLoginAtEpochMillis: Long,
    public val isConnected: Boolean,
    public val hasError: Boolean,
    public val errorMessage: String? = null,
    public val isDefault: Boolean = false,
)

/**
 * Persisted account registry and current account selection.
 *
 * @property accounts accounts in stable display order
 * @property activeAccountId account currently shown by account-scoped screens
 * @property defaultAccountId account preferred for new global actions
 */
public data class AccountRegistryState(
    public val accounts: List<AccountSummary> = emptyList(),
    public val activeAccountId: String? = null,
    public val defaultAccountId: String? = null,
)
