package dev.kosslan.mail.core.jmap

import java.util.UUID
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StalwartAccountSecurityIntegrationTest {
    @Test
    fun `account security round trips against Stalwart without leaving credentials`() =
        runBlocking {
            val serverUrl = environment("STALWART_URL", SECURITY_SERVER_URL)
            val username = environment("STALWART_TEST_USER", SECURITY_TEST_USER)
            val password = environment("STALWART_TEST_PASSWORD", SECURITY_TEST_PASSWORD)
            val api = AccountSecurityApi(connectedClient(serverUrl, username, password))

            assertTrue(api.isSupported)
            val original = api.getOverview()
            roundTripDisplayName(api, original.displayName)
            AccountCredentialKind.entries.forEach { kind ->
                roundTripCredential(api, kind)
            }
            roundTripPassword(serverUrl, username, password, api)
        }

    private suspend fun roundTripDisplayName(api: AccountSecurityApi, original: String) {
        val temporary = "Android test ${UUID.randomUUID().toString().take(8)}"
        try {
            api.updateDisplayName(temporary)
            assertEquals(temporary, api.getOverview().displayName)
        } finally {
            api.updateDisplayName(original)
        }
    }

    private suspend fun roundTripCredential(api: AccountSecurityApi, kind: AccountCredentialKind) {
        var created: CreatedAccountCredential? = null
        try {
            created =
                api.createCredential(
                    kind,
                    AccountCredentialInput("Android Mail integration ${UUID.randomUUID()}"),
                )
            assertTrue(created.secret.isNotBlank())
            val overview = api.getOverview()
            val ids =
                when (kind) {
                    AccountCredentialKind.APP_PASSWORD ->
                        overview.appPasswords.map(AccountCredentialInfo::id)

                    AccountCredentialKind.API_KEY ->
                        overview.apiKeys.map(AccountCredentialInfo::id)
                }
            assertTrue(created.id in ids)
        } finally {
            created?.let { api.removeCredential(kind, it.id) }
        }
        val remaining = api.getOverview()
        assertFalse(
            created.id in
                when (kind) {
                    AccountCredentialKind.APP_PASSWORD ->
                        remaining.appPasswords.map(AccountCredentialInfo::id)

                    AccountCredentialKind.API_KEY ->
                        remaining.apiKeys.map(AccountCredentialInfo::id)
                },
        )
    }

    private suspend fun roundTripPassword(
        serverUrl: String,
        username: String,
        originalPassword: String,
        originalApi: AccountSecurityApi,
    ) {
        val temporaryPassword = "integration-${UUID.randomUUID()}"
        var temporaryIsActive = false
        try {
            originalApi.changePassword(originalPassword, temporaryPassword)
            temporaryIsActive = true
            val temporaryApi =
                AccountSecurityApi(connectedClient(serverUrl, username, temporaryPassword))
            temporaryApi.changePassword(temporaryPassword, originalPassword)
            temporaryIsActive = false
            assertTrue(connectedClient(serverUrl, username, originalPassword).isConnected)
        } finally {
            if (temporaryIsActive) {
                restorePassword(serverUrl, username, originalPassword, temporaryPassword)
            }
        }
    }

    private suspend fun restorePassword(
        serverUrl: String,
        username: String,
        originalPassword: String,
        temporaryPassword: String,
    ) {
        val restored =
            runCatching {
                val api =
                    AccountSecurityApi(connectedClient(serverUrl, username, temporaryPassword))
                api.changePassword(temporaryPassword, originalPassword)
            }.isSuccess
        check(restored || connectedClient(serverUrl, username, originalPassword).isConnected) {
            "Integration test could not restore the original Stalwart password"
        }
    }

    private suspend fun connectedClient(
        serverUrl: String,
        username: String,
        password: String,
    ): JmapClient = JmapClient(OkHttpClient()).also { client ->
        client.connect(serverUrl, Credentials.Basic(username, password))
    }

    private fun environment(name: String, default: String): String =
        System.getenv(name)?.takeIf(String::isNotBlank) ?: default
}

private const val SECURITY_SERVER_URL = "http://127.0.0.1:18080"
private const val SECURITY_TEST_USER = "organizer@android-mail.test"
private const val SECURITY_TEST_PASSWORD = "integration-password"
