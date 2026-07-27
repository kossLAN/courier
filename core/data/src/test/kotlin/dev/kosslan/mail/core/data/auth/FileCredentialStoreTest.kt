package dev.kosslan.mail.core.data.auth

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import java.nio.file.Files
import java.nio.file.Path
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class FileCredentialStoreTest {
    @TempDir
    lateinit var temporaryDirectory: Path

    @Test
    fun `round trips password credentials without writing plaintext secrets`() = runTest {
        val store = store()
        val credentials =
            AccountCredentials.create(
                serverUrl = "https://mail.example.com/",
                username = "person@example.com",
                authentication = AccountAuthentication.Password("correct horse battery staple"),
                clientCertificateAlias = "work-certificate",
            )

        assertEquals(AppResult.Success(Unit), store.save(credentials))
        assertEquals(AppResult.Success(credentials), store.load(credentials.accountId))

        val bytes = Files.readAllBytes(Files.list(temporaryDirectory).findFirst().orElseThrow())
        assertFalse(bytes.decodeToString().contains("correct horse battery staple"))
        assertFalse(bytes.decodeToString().contains("person@example.com"))
    }

    @Test
    fun `round trips the complete OAuth bundle`() = runTest {
        val store = store()
        val credentials =
            AccountCredentials.create(
                serverUrl = "https://mail.example.com",
                username = "oauth@example.com",
                authentication =
                    AccountAuthentication.Bearer(
                        OAuthCredentialBundle(
                            accessToken = "access-token",
                            refreshToken = "refresh-token",
                            expiresAtEpochMillis = 1_700_000_000_000L,
                            tokenEndpoint = "https://auth.example.com/token",
                            clientId = "android-mail",
                        ),
                    ),
            )

        store.save(credentials)

        assertEquals(AppResult.Success(credentials), store.load(credentials.accountId))
    }

    @Test
    fun `restores a legacy bare server hostname as HTTPS`() = runTest {
        val store = store()
        val legacyCredentials =
            AccountCredentials(
                accountId = "person@example.com@mail.example.com",
                serverUrl = "mail.example.com",
                username = "person@example.com",
                authentication = AccountAuthentication.Password("secret"),
            )
        store.save(legacyCredentials)

        val restored = store.load(legacyCredentials.accountId)

        assertEquals(
            AppResult.Success(legacyCredentials.copy(serverUrl = "https://mail.example.com")),
            restored,
        )
    }

    @Test
    fun `returns null for an account that has no credential file`() = runTest {
        assertEquals(
            AppResult.Success(null),
            store().load("missing@example.com@mail.example.com"),
        )
    }

    @Test
    fun `removes credentials without affecting another account`() = runTest {
        val store = store()
        val first = passwordCredentials("first@example.com")
        val second = passwordCredentials("second@example.com")
        store.save(first)
        store.save(second)

        assertEquals(AppResult.Success(Unit), store.remove(first.accountId))

        assertEquals(AppResult.Success(null), store.load(first.accountId))
        assertEquals(AppResult.Success(second), store.load(second.accountId))
    }

    @Test
    fun `maps corrupted ciphertext to a storage error`() = runTest {
        val store = store()
        val credentials = passwordCredentials("person@example.com")
        store.save(credentials)
        val file = Files.list(temporaryDirectory).findFirst().orElseThrow()
        Files.write(file, byteArrayOf(1, 2, 3))

        val result = store.load(credentials.accountId)

        val failure = assertInstanceOf(AppResult.Failure::class.java, result)
        assertInstanceOf(AppError.Storage::class.java, failure.error)
        assertNull((failure.error as AppError.Storage).message)
    }

    private fun store(): FileCredentialStore = FileCredentialStore(
        directory = temporaryDirectory.toFile(),
        cipher = ReversingCredentialCipher(),
        ioDispatcher = Dispatchers.Unconfined,
    )

    private fun passwordCredentials(username: String): AccountCredentials =
        AccountCredentials.create(
            serverUrl = "https://mail.example.com",
            username = username,
            authentication = AccountAuthentication.Password("secret"),
        )

    private class ReversingCredentialCipher : CredentialCipher {
        override fun encrypt(plaintext: ByteArray, associatedData: ByteArray): ByteArray =
            (plaintext + associatedData).reversedArray()

        override fun decrypt(ciphertext: ByteArray, associatedData: ByteArray): ByteArray {
            val decoded = ciphertext.reversedArray()
            check(decoded.takeLast(associatedData.size).toByteArray().contentEquals(associatedData))
            return decoded.dropLast(associatedData.size).toByteArray()
        }
    }
}
