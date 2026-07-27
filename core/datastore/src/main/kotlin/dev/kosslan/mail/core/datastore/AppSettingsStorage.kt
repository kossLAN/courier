package dev.kosslan.mail.core.datastore

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStoreFile
import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.model.AccountSettingsOverrides
import dev.kosslan.mail.core.model.AppSettings
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Transactional persistence for the complete non-secret settings document. */
public interface AppSettingsStorage {
    /** Continuously emits the latest settings. */
    public val settings: Flow<AppSettings>

    /** Atomically applies [transform] to global settings. */
    public suspend fun update(transform: (AppSettings) -> AppSettings): AppResult<Unit>

    /** Atomically applies [transform] to the overrides for [accountId]. */
    public suspend fun updateAccount(
        accountId: String,
        transform: (AccountSettingsOverrides) -> AccountSettingsOverrides,
    ): AppResult<Unit>

    /** Removes every account-specific setting owned by [accountId]. */
    public suspend fun removeAccount(accountId: String): AppResult<Unit>
}

/** Android DataStore implementation for application preferences. */
public class AndroidAppSettingsStorage(context: Context, scope: CoroutineScope) :
    AppSettingsStorage {
    private val delegate: AppSettingsStorage =
        DataStoreAppSettingsStorage(
            DataStoreFactory.create(
                serializer = AppSettingsSerializer,
                corruptionHandler = ReplaceFileCorruptionHandler { AppSettings() },
                scope = scope,
                produceFile = {
                    context.applicationContext.dataStoreFile(APP_SETTINGS_FILE)
                },
            ),
        )

    override val settings: Flow<AppSettings>
        get() = delegate.settings

    override suspend fun update(transform: (AppSettings) -> AppSettings): AppResult<Unit> =
        delegate.update(transform)

    override suspend fun updateAccount(
        accountId: String,
        transform: (AccountSettingsOverrides) -> AccountSettingsOverrides,
    ): AppResult<Unit> = delegate.updateAccount(accountId, transform)

    override suspend fun removeAccount(accountId: String): AppResult<Unit> =
        delegate.removeAccount(accountId)
}

internal class DataStoreAppSettingsStorage(private val dataStore: DataStore<AppSettings>) :
    AppSettingsStorage {
    override val settings: Flow<AppSettings> =
        dataStore.data
            .catch { error ->
                if (error is IOException) emit(AppSettings()) else throw error
            }.distinctUntilChanged()

    override suspend fun update(transform: (AppSettings) -> AppSettings): AppResult<Unit> =
        updateData(transform)

    override suspend fun updateAccount(
        accountId: String,
        transform: (AccountSettingsOverrides) -> AccountSettingsOverrides,
    ): AppResult<Unit> = updateData { current ->
        val existing = current.accountOverrides[accountId] ?: AccountSettingsOverrides()
        current.copy(
            accountOverrides = current.accountOverrides + (accountId to transform(existing)),
        )
    }

    override suspend fun removeAccount(accountId: String): AppResult<Unit> = updateData { current ->
        current.copy(accountOverrides = current.accountOverrides - accountId)
    }

    private suspend fun updateData(transform: (AppSettings) -> AppSettings): AppResult<Unit> = try {
        dataStore.updateData(transform)
        AppResult.Success(Unit)
    } catch (error: IOException) {
        AppResult.Failure(AppError.Storage(error.message))
    }
}

internal object AppSettingsSerializer : Serializer<AppSettings> {
    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    override val defaultValue: AppSettings = AppSettings()

    override suspend fun readFrom(input: InputStream): AppSettings = try {
        json.decodeFromString(input.readBytes().decodeToString())
    } catch (error: SerializationException) {
        throw CorruptionException("Could not decode application settings", error)
    }

    override suspend fun writeTo(t: AppSettings, output: OutputStream) {
        output.write(json.encodeToString(t).encodeToByteArray())
    }
}

private const val APP_SETTINGS_FILE = "app_settings.json"
