package dev.kosslan.mail.core.data.session

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.auth.AccountCredentials
import dev.kosslan.mail.core.data.mail.MailRepository
import dev.kosslan.mail.core.model.AccountSummary
import dev.kosslan.mail.core.model.EmailSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class AccountBootstrapperTest {
    @Test
    fun `start restores registered accounts exactly once`() = runTest {
        val sessionManager = RecordingSessionManager()
        val bootstrapper = AccountBootstrapper(sessionManager, this)

        bootstrapper.start()
        bootstrapper.start()
        yield()

        assertEquals(1, sessionManager.restoreCount)
    }
}

private class RecordingSessionManager : AccountSessionManager {
    override val sessions: StateFlow<Map<String, AccountSessionState>> =
        MutableStateFlow(emptyMap())

    var restoreCount: Int = 0
        private set

    override suspend fun connect(credentials: AccountCredentials): AppResult<AccountSummary> =
        error("Not used")

    override suspend fun restore(): AppResult<Unit> {
        restoreCount += 1
        return AppResult.Success(Unit)
    }

    override suspend fun remove(accountId: String): AppResult<Unit> = error("Not used")

    override fun mailRepository(accountId: String): MailRepository? = null

    override suspend fun sync(accountId: String): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun syncConnected(): Map<String, AppResult<Unit>> = emptyMap()

    override suspend fun flushPendingMutations(): Map<String, AppResult<Unit>> = emptyMap()

    override suspend fun registerPushAccounts(
        fcmToken: String,
        relayBaseUrl: String,
    ): List<AppResult<Unit>> = emptyList()

    override suspend fun renewPushAccounts(): List<AppResult<Unit>> = emptyList()

    override suspend fun accountIdForPush(deviceClientId: String): AppResult<String?> =
        AppResult.Success(null)

    override suspend fun fetchNewMailNotifications(
        accountId: String,
    ): AppResult<List<EmailSummary>> = AppResult.Success(emptyList())

    override fun closeAll() = Unit
}
