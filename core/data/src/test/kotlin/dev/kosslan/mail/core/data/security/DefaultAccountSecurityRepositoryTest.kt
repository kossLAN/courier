package dev.kosslan.mail.core.data.security

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.jmap.AccountCredentialInfo
import dev.kosslan.mail.core.jmap.AccountCredentialInput
import dev.kosslan.mail.core.jmap.AccountCredentialKind
import dev.kosslan.mail.core.jmap.AccountSecurityOverview
import dev.kosslan.mail.core.jmap.CreatedAccountCredential
import dev.kosslan.mail.core.jmap.EncryptionAtRest
import dev.kosslan.mail.core.jmap.NetworkException
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DefaultAccountSecurityRepositoryTest {
    @Test
    fun `loads and maps Stalwart security state`() = runTest {
        val remote = FakeSecurityRemote()
        remote.overview =
            AccountSecurityOverview(
                otpEnabled = true,
                appPasswords =
                    listOf(
                        AccountCredentialInfo(
                            id = "app-1",
                            description = "Phone",
                            createdAt = "2026-07-01T00:00:00Z",
                            expiresAt = null,
                            allowedIps = listOf("192.0.2.4"),
                        ),
                    ),
                apiKeys = emptyList(),
                displayName = "Ada",
                encryptionAtRest = EncryptionAtRest.AES_256,
            )
        val repository = DefaultAccountSecurityRepository(remote)

        val result = repository.load()

        assertTrue(result is AppResult.Success)
        val state = (result as AppResult.Success).value
        assertTrue(state.totpEnabled)
        assertEquals("Ada", state.displayName)
        assertEquals(SecurityEncryption.AES_256, state.encryption)
        assertEquals("Phone", state.appPasswords.single().description)
    }

    @Test
    fun `capability absence returns a typed unavailable result without a remote call`() = runTest {
        val remote = FakeSecurityRemote(isSupported = false)
        val repository = DefaultAccountSecurityRepository(remote)

        val result = repository.load()

        assertTrue(result is AppResult.Failure)
        assertEquals("unsupported", (result as AppResult.Failure).error.code())
        assertEquals(0, remote.loadCalls)
    }

    @Test
    fun `password change persists the replacement credential only after server success`() =
        runTest {
            val remote = FakeSecurityRemote()
            var persisted: String? = null
            val repository =
                DefaultAccountSecurityRepository(remote) { password ->
                    persisted = password
                    AppResult.Success(Unit)
                }

            val result = repository.changePassword("old", "new")

            assertTrue(result is AppResult.Success)
            assertEquals("new", remote.newPassword)
            assertEquals("new", persisted)
        }

    @Test
    fun `server failure does not replace the persisted password`() = runTest {
        val remote = FakeSecurityRemote()
        remote.failure = NetworkException("offline")
        var persisted = false
        val repository =
            DefaultAccountSecurityRepository(remote) {
                persisted = true
                AppResult.Success(Unit)
            }

        val result = repository.changePassword("old", "new")

        assertTrue(result is AppResult.Failure)
        assertFalse(persisted)
    }

    @Test
    fun `creates and revokes the selected credential kind`() = runTest {
        val remote = FakeSecurityRemote()
        val repository = DefaultAccountSecurityRepository(remote)
        val request =
            NewSecurityCredential(
                description = "Laptop",
                expiresAt = "2027-01-01T00:00:00Z",
                allowedIps = listOf("192.0.2.4"),
            )

        val created = repository.createCredential(SecurityCredentialKind.API_KEY, request)
        repository.removeCredential(SecurityCredentialKind.API_KEY, "key-1")

        assertEquals(AccountCredentialKind.API_KEY, remote.createdKind)
        assertEquals("Laptop", remote.createdInput?.description)
        assertEquals(AccountCredentialKind.API_KEY to "key-1", remote.removed)
        assertEquals("created-secret", (created as AppResult.Success).value.secret)
    }
}

private class FakeSecurityRemote(
    override val isSupported: Boolean = true,
    override val isPasswordAuthentication: Boolean = true,
) : AccountSecurityRemoteDataSource {
    override val username: String = "ada@example.com"
    var overview =
        AccountSecurityOverview(
            otpEnabled = false,
            appPasswords = emptyList(),
            apiKeys = emptyList(),
            displayName = "",
            encryptionAtRest = EncryptionAtRest.DISABLED,
        )
    var failure: Exception? = null
    var loadCalls = 0
    var newPassword: String? = null
    var createdKind: AccountCredentialKind? = null
    var createdInput: AccountCredentialInput? = null
    var removed: Pair<AccountCredentialKind, String>? = null

    override suspend fun overview(): AccountSecurityOverview {
        loadCalls++
        failure?.let { throw it }
        return overview
    }

    override suspend fun changePassword(currentPassword: String, newPassword: String) {
        failure?.let { throw it }
        this.newPassword = newPassword
    }

    override suspend fun updateDisplayName(displayName: String) = Unit

    override suspend fun enableTotp(currentPassword: String, otpUrl: String, code: String) = Unit

    override suspend fun disableTotp(currentPassword: String) = Unit

    override suspend fun createCredential(
        kind: AccountCredentialKind,
        input: AccountCredentialInput,
    ): CreatedAccountCredential {
        createdKind = kind
        createdInput = input
        return CreatedAccountCredential("created-id", "created-secret")
    }

    override suspend fun removeCredential(kind: AccountCredentialKind, credentialId: String) {
        removed = kind to credentialId
    }
}

private fun AppError.code(): String = when (this) {
    is AppError.Method -> type
    else -> ""
}
