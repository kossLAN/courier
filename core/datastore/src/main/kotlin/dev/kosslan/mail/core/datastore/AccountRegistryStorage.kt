package dev.kosslan.mail.core.datastore

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.dataStoreFile
import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.model.AccountRegistryState
import dev.kosslan.mail.core.model.AccountSummary
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Transactional persistence for account metadata and current selection. */
public interface AccountRegistryStorage {
    /** Continuously emits the current registry state. */
    public val state: Flow<AccountRegistryState>

    /** Adds or updates [account], enforcing the application account limit. */
    public suspend fun add(account: AccountSummary): AppResult<String>

    /** Removes [accountId] and repairs active/default selection. */
    public suspend fun remove(accountId: String): AppResult<Unit>

    /** Selects [accountId] when it exists. */
    public suspend fun setActive(accountId: String): AppResult<Unit>

    /** Makes [accountId] the default when it exists. */
    public suspend fun setDefault(accountId: String): AppResult<Unit>

    /** Updates the non-secret connection status shown for [accountId]. */
    public suspend fun updateConnection(
        accountId: String,
        isConnected: Boolean,
        errorMessage: String?,
    ): AppResult<Unit>
}

/** Android DataStore implementation whose state survives process death. */
public class AndroidAccountRegistryStorage(context: Context, scope: CoroutineScope) :
    AccountRegistryStorage {
    private val delegate: AccountRegistryStorage =
        DataStoreAccountRegistryStorage(
            DataStoreFactory.create(
                serializer = AccountRegistrySerializer,
                scope = scope,
                produceFile = {
                    context.applicationContext.dataStoreFile(ACCOUNT_REGISTRY_FILE)
                },
            ),
        )

    override val state: Flow<AccountRegistryState>
        get() = delegate.state

    override suspend fun add(account: AccountSummary): AppResult<String> = delegate.add(account)

    override suspend fun remove(accountId: String): AppResult<Unit> = delegate.remove(accountId)

    override suspend fun setActive(accountId: String): AppResult<Unit> =
        delegate.setActive(accountId)

    override suspend fun setDefault(accountId: String): AppResult<Unit> =
        delegate.setDefault(accountId)

    override suspend fun updateConnection(
        accountId: String,
        isConnected: Boolean,
        errorMessage: String?,
    ): AppResult<Unit> = delegate.updateConnection(accountId, isConnected, errorMessage)
}

internal class DataStoreAccountRegistryStorage(
    private val dataStore: DataStore<AccountRegistryFile>,
) : AccountRegistryStorage {
    override val state: Flow<AccountRegistryState> =
        dataStore.data
            .catch { error ->
                if (error is IOException) {
                    emit(AccountRegistryFile())
                } else {
                    throw error
                }
            }.map(AccountRegistryFile::toDomain)
            .distinctUntilChanged()

    override suspend fun add(account: AccountSummary): AppResult<String> {
        var failure: AppResult.Failure? = null
        return try {
            dataStore.updateData { file ->
                when (val result = AccountRegistryMutations.add(file.toDomain(), account)) {
                    is AppResult.Success -> result.value.toFile()

                    is AppResult.Failure -> {
                        failure = result
                        file
                    }
                }
            }
            failure ?: AppResult.Success(account.id)
        } catch (_: IOException) {
            AppResult.Failure(AppError.Storage())
        }
    }

    override suspend fun remove(accountId: String): AppResult<Unit> =
        update { AccountRegistryMutations.remove(it, accountId) }

    override suspend fun setActive(accountId: String): AppResult<Unit> =
        update { AccountRegistryMutations.setActive(it, accountId) }

    override suspend fun setDefault(accountId: String): AppResult<Unit> =
        update { AccountRegistryMutations.setDefault(it, accountId) }

    override suspend fun updateConnection(
        accountId: String,
        isConnected: Boolean,
        errorMessage: String?,
    ): AppResult<Unit> = update {
        AccountRegistryMutations.updateConnection(
            state = it,
            accountId = accountId,
            isConnected = isConnected,
            errorMessage = errorMessage,
        )
    }

    private suspend fun update(
        mutation: (AccountRegistryState) -> AccountRegistryState,
    ): AppResult<Unit> = try {
        dataStore.updateData { mutation(it.toDomain()).toFile() }
        AppResult.Success(Unit)
    } catch (_: IOException) {
        AppResult.Failure(AppError.Storage())
    }
}

@Serializable
internal data class AccountRegistryFile(
    val accounts: List<AccountFile> = emptyList(),
    val activeAccountId: String? = null,
    val defaultAccountId: String? = null,
) {
    fun toDomain(): AccountRegistryState = AccountRegistryState(
        accounts = accounts.map(AccountFile::toDomain),
        activeAccountId = activeAccountId,
        defaultAccountId = defaultAccountId,
    )
}

@Serializable
internal data class AccountFile(
    val id: String,
    val serverUrl: String,
    val username: String,
    val displayName: String,
    val email: String,
    val lastLoginAtEpochMillis: Long,
    val isConnected: Boolean,
    val hasError: Boolean,
    val errorMessage: String? = null,
    val isDefault: Boolean = false,
) {
    fun toDomain(): AccountSummary = AccountSummary(
        id = id,
        serverUrl = serverUrl,
        username = username,
        displayName = displayName,
        email = email,
        lastLoginAtEpochMillis = lastLoginAtEpochMillis,
        isConnected = isConnected,
        hasError = hasError,
        errorMessage = errorMessage,
        isDefault = isDefault,
    )
}

private fun AccountRegistryState.toFile(): AccountRegistryFile = AccountRegistryFile(
    accounts =
        accounts.map {
            AccountFile(
                id = it.id,
                serverUrl = it.serverUrl,
                username = it.username,
                displayName = it.displayName,
                email = it.email,
                lastLoginAtEpochMillis = it.lastLoginAtEpochMillis,
                isConnected = it.isConnected,
                hasError = it.hasError,
                errorMessage = it.errorMessage,
                isDefault = it.isDefault,
            )
        },
    activeAccountId = activeAccountId,
    defaultAccountId = defaultAccountId,
)

private object AccountRegistrySerializer : Serializer<AccountRegistryFile> {
    private val json: Json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    override val defaultValue: AccountRegistryFile = AccountRegistryFile()

    override suspend fun readFrom(input: InputStream): AccountRegistryFile = try {
        json.decodeFromString(input.readBytes().decodeToString())
    } catch (error: SerializationException) {
        throw CorruptionException("Could not decode account registry", error)
    }

    override suspend fun writeTo(t: AccountRegistryFile, output: OutputStream) {
        output.write(json.encodeToString(t).encodeToByteArray())
    }
}

private const val ACCOUNT_REGISTRY_FILE: String = "account_registry.json"
