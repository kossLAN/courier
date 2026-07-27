package dev.kosslan.mail.core.data.settings

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.datastore.AppSettingsStorage
import dev.kosslan.mail.core.model.AccountSettingsOverrides
import dev.kosslan.mail.core.model.AppSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Feature-facing access to global and account-specific application settings. */
public interface SettingsRepository {
    /** Observes the global settings document without account replacements. */
    public fun observeGlobal(): Flow<AppSettings>

    /** Observes settings resolved for [accountId]. */
    public fun observe(accountId: String): Flow<AppSettings>

    /** Atomically updates global settings. */
    public suspend fun update(transform: (AppSettings) -> AppSettings): AppResult<Unit>

    /** Atomically updates the replacements owned by [accountId]. */
    public suspend fun updateAccount(
        accountId: String,
        transform: (AccountSettingsOverrides) -> AccountSettingsOverrides,
    ): AppResult<Unit>
}

internal class DefaultSettingsRepository(private val storage: AppSettingsStorage) :
    SettingsRepository {
    override fun observeGlobal(): Flow<AppSettings> = storage.settings

    override fun observe(accountId: String): Flow<AppSettings> = storage.settings
        .map { it.effectiveFor(accountId) }
        .distinctUntilChanged()

    override suspend fun update(transform: (AppSettings) -> AppSettings): AppResult<Unit> =
        storage.update(transform)

    override suspend fun updateAccount(
        accountId: String,
        transform: (AccountSettingsOverrides) -> AccountSettingsOverrides,
    ): AppResult<Unit> = storage.updateAccount(accountId, transform)
}
