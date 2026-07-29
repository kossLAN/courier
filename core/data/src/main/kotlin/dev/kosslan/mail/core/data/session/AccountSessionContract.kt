package dev.kosslan.mail.core.data.session

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.auth.AccountCredentials
import dev.kosslan.mail.core.data.calendar.CalendarRepository
import dev.kosslan.mail.core.data.compose.ComposeRepositories
import dev.kosslan.mail.core.data.contact.ContactRepository
import dev.kosslan.mail.core.data.files.FileRepository
import dev.kosslan.mail.core.data.filter.FilterRepository
import dev.kosslan.mail.core.data.mail.MailRepository
import dev.kosslan.mail.core.data.security.AccountSecurityRepository
import dev.kosslan.mail.core.model.AccountFeatureAvailability
import dev.kosslan.mail.core.model.AccountRegistryState
import dev.kosslan.mail.core.model.AccountSummary
import dev.kosslan.mail.core.model.EmailSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf

/** Lifecycle state of one account's process-local session. */
public enum class AccountSessionStatus {
    /** Credentials are being restored or initially verified. */
    CONNECTING,

    /** The JMAP session is ready for account-scoped work. */
    CONNECTED,

    /** Restoration or authentication failed. */
    ERROR,
}

/**
 * UI-safe state for one account session.
 *
 * @property accountId stable local account identifier
 * @property status current connection lifecycle state
 * @property error typed failure when [status] is [AccountSessionStatus.ERROR]
 * @property features optional server-backed product surfaces
 */
public data class AccountSessionState(
    public val accountId: String,
    public val status: AccountSessionStatus,
    public val error: AppError? = null,
    public val features: AccountFeatureAvailability = AccountFeatureAvailability(),
)

/** Owns all process-local account clients and their coroutine lifetimes. */
@Suppress("TooManyFunctions") // One public boundary for account-scoped background work.
public interface AccountSessionManager {
    /** Current connection state keyed by local account id. */
    public val sessions: StateFlow<Map<String, AccountSessionState>>

    /** Persisted accounts and the account currently selected by the user. */
    public val accounts: Flow<AccountRegistryState>
        get() = flowOf(AccountRegistryState())

    /** Connects, persists, and registers a newly authenticated account. */
    public suspend fun connect(credentials: AccountCredentials): AppResult<AccountSummary>

    /** Restores all registered accounts from encrypted credentials. */
    public suspend fun restore(): AppResult<Unit>

    /** Closes and permanently removes one account's local private state. */
    public suspend fun remove(accountId: String): AppResult<Unit>

    /** Selects a connected [accountId] for account-scoped screens. */
    public suspend fun selectAccount(accountId: String): AppResult<Unit> =
        AppResult.Failure(AppError.Authentication("Account session is not connected"))

    /** Returns the active cache-first mail repository for [accountId]. */
    public fun mailRepository(accountId: String): MailRepository?

    /** Returns the active cache-first calendar repository for [accountId]. */
    public fun calendarRepository(accountId: String): CalendarRepository? = null

    /**
     * Returns every connected account's calendars as one repository, routing
     * each write back to the account that owns the target calendar or event.
     */
    public fun unifiedCalendarRepository(): CalendarRepository? = null

    /** Returns the active cache-first contacts repository for [accountId]. */
    public fun contactRepository(accountId: String): ContactRepository? = null

    /** Returns the active cache-first files repository for [accountId]. */
    public fun fileRepository(accountId: String): FileRepository? = null

    /** Returns the active Sieve filters repository for [accountId]. */
    public fun filterRepository(accountId: String): FilterRepository? = null

    /** Returns the capability-gated account security repository for [accountId]. */
    public fun accountSecurityRepository(accountId: String): AccountSecurityRepository? = null

    /**
     * Returns every connected account's inbox as one repository, routing each
     * write back to the account that owns the message.
     */
    public fun unifiedMailRepository(): MailRepository? = null

    /** Returns active compose, identity, and template repositories for [accountId]. */
    public fun composeRepositories(accountId: String): ComposeRepositories? = null

    /** Synchronizes one connected account and flushes its durable outbox. */
    public suspend fun sync(accountId: String): AppResult<Unit>

    /** Synchronizes every currently connected account. */
    public suspend fun syncConnected(): Map<String, AppResult<Unit>>

    /** Replays durable outboxes for every currently connected account. */
    public suspend fun flushPendingMutations(): Map<String, AppResult<Unit>>

    /** Registers every connected account against [relayBaseUrl] using one device FCM token. */
    public suspend fun registerPushAccounts(
        fcmToken: String,
        relayBaseUrl: String = DEFAULT_PUSH_RELAY_BASE_URL,
    ): List<AppResult<Unit>>

    /** Renews every persisted account registration using its most recent FCM token. */
    public suspend fun renewPushAccounts(): List<AppResult<Unit>>

    /** Resolves a relay-delivered [deviceClientId] to its local account id. */
    public suspend fun accountIdForPush(deviceClientId: String): AppResult<String?>

    /**
     * Fetches and atomically claims the unseen inbox mail that has not been
     * announced yet, oldest first, so each arrival is notified exactly once.
     */
    public suspend fun fetchNewMailNotifications(accountId: String): AppResult<List<EmailSummary>>

    /** Closes every process-local session without deleting persisted state. */
    public fun closeAll()
}

/** Hosted relay retained from the RN application's public push protocol. */
public const val DEFAULT_PUSH_RELAY_BASE_URL: String =
    "https://notifications.relay.couriermail.org"

/**
 * Local account id selecting every connected account's merged inbox.
 *
 * A real account id is always `username@host`, so no signed-in account can
 * collide with this colon-scheme sentinel.
 */
public const val UNIFIED_ACCOUNT_ID: String = "courier:unified"

/** Mailbox id of the synthetic inbox merging every connected account. */
public const val UNIFIED_INBOX_MAILBOX_ID: String = "courier:unified/inbox"
