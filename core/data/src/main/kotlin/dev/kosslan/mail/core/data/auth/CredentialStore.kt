package dev.kosslan.mail.core.data.auth

import android.content.Context
import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.GeneralSecurityException
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Encrypted, per-account private credential storage. */
public interface CredentialStore {
    /** Replaces the encrypted credential blob for one account. */
    public suspend fun save(credentials: AccountCredentials): AppResult<Unit>

    /** Loads credentials for [accountId], or success with `null` when absent. */
    public suspend fun load(accountId: String): AppResult<AccountCredentials?>

    /** Permanently removes the credential blob for [accountId]. */
    public suspend fun remove(accountId: String): AppResult<Unit>
}

/**
 * Credential store backed by AndroidKeyStore AES-GCM and app-private files.
 *
 * Files live in `noBackupFilesDir` and are additionally covered by the app's
 * explicit backup exclusions.
 */
public class AndroidCredentialStore(context: Context, ioDispatcher: CoroutineDispatcher) :
    CredentialStore {
    private val delegate: CredentialStore =
        FileCredentialStore(
            directory = File(context.noBackupFilesDir, CREDENTIAL_DIRECTORY),
            cipher = AndroidKeyStoreCredentialCipher(),
            ioDispatcher = ioDispatcher,
        )

    override suspend fun save(credentials: AccountCredentials): AppResult<Unit> =
        delegate.save(credentials)

    override suspend fun load(accountId: String): AppResult<AccountCredentials?> =
        delegate.load(accountId)

    override suspend fun remove(accountId: String): AppResult<Unit> = delegate.remove(accountId)
}

internal class FileCredentialStore(
    private val directory: File,
    private val cipher: CredentialCipher,
    private val ioDispatcher: CoroutineDispatcher,
    private val json: Json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        },
) : CredentialStore {
    override suspend fun save(credentials: AccountCredentials): AppResult<Unit> = storageResult {
        val accountIdBytes = credentials.accountId.encodeToByteArray()
        val plaintext = json.encodeToString(credentials).encodeToByteArray()
        writeAtomically(file(credentials.accountId), cipher.encrypt(plaintext, accountIdBytes))
    }

    override suspend fun load(accountId: String): AppResult<AccountCredentials?> = storageResult {
        val file = file(accountId)
        if (!file.exists()) {
            null
        } else {
            val plaintext =
                cipher.decrypt(
                    ciphertext = file.readBytes(),
                    associatedData = accountId.encodeToByteArray(),
                )
            json
                .decodeFromString<AccountCredentials>(plaintext.decodeToString())
                .withNormalizedServerUrl()
        }
    }

    override suspend fun remove(accountId: String): AppResult<Unit> = storageResult {
        val target = file(accountId)
        if (target.exists() && !target.delete()) {
            throw IOException("Could not remove credential file")
        }
    }

    private suspend fun <Value> storageResult(block: () -> Value): AppResult<Value> =
        withContext(ioDispatcher) {
            try {
                AppResult.Success(block())
            } catch (_: IOException) {
                AppResult.Failure(AppError.Storage())
            } catch (_: GeneralSecurityException) {
                AppResult.Failure(AppError.Storage())
            } catch (_: SerializationException) {
                AppResult.Failure(AppError.Storage())
            } catch (_: SecurityException) {
                AppResult.Failure(AppError.Storage())
            } catch (_: IllegalStateException) {
                AppResult.Failure(AppError.Storage())
            }
        }

    private fun file(accountId: String): File =
        File(directory, "${accountId.sha256Hex()}$CREDENTIAL_FILE_SUFFIX")

    private fun writeAtomically(target: File, bytes: ByteArray) {
        if (!directory.exists() && !directory.mkdirs()) {
            throw IOException("Could not create credential directory")
        }
        val temporary = File.createTempFile(target.name, TEMPORARY_SUFFIX, directory)
        try {
            FileOutputStream(temporary).use {
                it.write(bytes)
                it.fd.sync()
            }
            Files.move(
                temporary.toPath(),
                target.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } finally {
            temporary.delete()
        }
    }
}

internal interface CredentialCipher {
    fun encrypt(plaintext: ByteArray, associatedData: ByteArray): ByteArray

    fun decrypt(ciphertext: ByteArray, associatedData: ByteArray): ByteArray
}

private fun String.sha256Hex(): String = MessageDigest
    .getInstance(SHA_256)
    .digest(encodeToByteArray())
    .joinToString(separator = "") { byte -> "%02x".format(byte) }

private const val CREDENTIAL_DIRECTORY: String = "credentials"
private const val CREDENTIAL_FILE_SUFFIX: String = ".credentials"
private const val TEMPORARY_SUFFIX: String = ".tmp"
private const val SHA_256: String = "SHA-256"
