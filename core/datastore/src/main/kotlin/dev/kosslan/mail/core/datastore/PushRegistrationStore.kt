package dev.kosslan.mail.core.datastore

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.dataStoreFile
import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Process-death-safe routing metadata for one account's push subscription. */
@Serializable
public data class StoredPushRegistration(
    public val accountId: String,
    public val deviceClientId: String,
    public val subscriptionId: String?,
    public val relayBaseUrl: String,
    public val fcmToken: String? = null,
)

/** Transactional persistence for all account-to-push routing mappings. */
public interface PushRegistrationStore {
    /** Returns the saved registration for [accountId], if one exists. */
    public suspend fun get(accountId: String): AppResult<StoredPushRegistration?>

    /** Returns every saved account registration. */
    public suspend fun all(): AppResult<List<StoredPushRegistration>>

    /** Adds or atomically replaces [registration]. */
    public suspend fun save(registration: StoredPushRegistration): AppResult<Unit>

    /** Removes the registration owned by [accountId]. */
    public suspend fun delete(accountId: String): AppResult<Unit>
}

/** Android DataStore implementation whose routing metadata survives process death. */
public class AndroidPushRegistrationStore(context: Context, scope: CoroutineScope) :
    PushRegistrationStore {
    private val delegate: PushRegistrationStore =
        DataStorePushRegistrationStore(
            DataStoreFactory.create(
                serializer = PushRegistrationSerializer,
                scope = scope,
                produceFile = {
                    context.applicationContext.dataStoreFile(PUSH_REGISTRATION_FILE)
                },
            ),
        )

    override suspend fun get(accountId: String): AppResult<StoredPushRegistration?> =
        delegate.get(accountId)

    override suspend fun all(): AppResult<List<StoredPushRegistration>> = delegate.all()

    override suspend fun save(registration: StoredPushRegistration): AppResult<Unit> =
        delegate.save(registration)

    override suspend fun delete(accountId: String): AppResult<Unit> = delegate.delete(accountId)
}

internal class DataStorePushRegistrationStore(
    private val dataStore: DataStore<PushRegistrationFile>,
) : PushRegistrationStore {
    override suspend fun get(accountId: String): AppResult<StoredPushRegistration?> = try {
        AppResult.Success(
            dataStore.data.first().registrations.firstOrNull { it.accountId == accountId },
        )
    } catch (error: IOException) {
        AppResult.Failure(AppError.Storage(error.message))
    }

    override suspend fun all(): AppResult<List<StoredPushRegistration>> = try {
        AppResult.Success(dataStore.data.first().registrations)
    } catch (error: IOException) {
        AppResult.Failure(AppError.Storage(error.message))
    }

    override suspend fun save(registration: StoredPushRegistration): AppResult<Unit> =
        update { registrations ->
            PushRegistrationMutations.save(registrations, registration)
        }

    override suspend fun delete(accountId: String): AppResult<Unit> = update { registrations ->
        PushRegistrationMutations.delete(registrations, accountId)
    }

    private suspend fun update(
        mutation: (List<StoredPushRegistration>) -> List<StoredPushRegistration>,
    ): AppResult<Unit> = try {
        dataStore.updateData { file ->
            file.copy(registrations = mutation(file.registrations))
        }
        AppResult.Success(Unit)
    } catch (error: IOException) {
        AppResult.Failure(AppError.Storage(error.message))
    }
}

internal object PushRegistrationMutations {
    fun save(
        registrations: List<StoredPushRegistration>,
        registration: StoredPushRegistration,
    ): List<StoredPushRegistration> {
        val index = registrations.indexOfFirst { it.accountId == registration.accountId }
        return if (index == -1) {
            registrations + registration
        } else {
            registrations.toMutableList().apply { set(index, registration) }
        }
    }

    fun delete(
        registrations: List<StoredPushRegistration>,
        accountId: String,
    ): List<StoredPushRegistration> = registrations.filterNot { it.accountId == accountId }
}

@Serializable
internal data class PushRegistrationFile(
    val registrations: List<StoredPushRegistration> = emptyList(),
)

private object PushRegistrationSerializer : Serializer<PushRegistrationFile> {
    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    override val defaultValue: PushRegistrationFile = PushRegistrationFile()

    override suspend fun readFrom(input: InputStream): PushRegistrationFile = try {
        json.decodeFromString(input.readBytes().decodeToString())
    } catch (error: SerializationException) {
        throw CorruptionException("Could not decode push registrations", error)
    }

    override suspend fun writeTo(t: PushRegistrationFile, output: OutputStream) {
        output.write(json.encodeToString(t).encodeToByteArray())
    }
}

private const val PUSH_REGISTRATION_FILE = "push_registrations.json"
