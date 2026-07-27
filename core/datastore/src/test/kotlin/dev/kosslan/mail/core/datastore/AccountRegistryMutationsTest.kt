package dev.kosslan.mail.core.datastore

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.model.AccountRegistryState
import dev.kosslan.mail.core.model.AccountSummary
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.fail

class AccountRegistryMutationsTest {
    @Test
    fun `first account becomes active and default`() {
        val result = AccountRegistryMutations.add(AccountRegistryState(), account(1))

        val state = assertSuccess(result)
        assertEquals("account-1", state.activeAccountId)
        assertEquals("account-1", state.defaultAccountId)
        assertTrue(state.accounts.single().isDefault)
    }

    @Test
    fun `adding an existing account updates it without consuming another slot`() {
        val initial =
            assertSuccess(AccountRegistryMutations.add(AccountRegistryState(), account(1)))
        val updated =
            account(1).copy(
                displayName = "Updated Person",
                lastLoginAtEpochMillis = 200L,
            )

        val state = assertSuccess(AccountRegistryMutations.add(initial, updated))

        assertEquals(1, state.accounts.size)
        assertEquals("Updated Person", state.accounts.single().displayName)
        assertEquals(200L, state.accounts.single().lastLoginAtEpochMillis)
        assertTrue(state.accounts.single().isDefault)
    }

    @Test
    fun `rejects a sixth distinct account`() {
        val full =
            (1..5).fold(AccountRegistryState()) { state, index ->
                assertSuccess(AccountRegistryMutations.add(state, account(index)))
            }

        val result = AccountRegistryMutations.add(full, account(6))

        val failure = assertInstanceOf(AppResult.Failure::class.java, result)
        assertInstanceOf(AppError.Conflict::class.java, failure.error)
    }

    @Test
    fun `removing active default account promotes the first remaining account`() {
        val withFirst =
            assertSuccess(AccountRegistryMutations.add(AccountRegistryState(), account(1)))
        val withSecond = assertSuccess(AccountRegistryMutations.add(withFirst, account(2)))

        val state = AccountRegistryMutations.remove(withSecond, "account-1")

        assertEquals("account-2", state.activeAccountId)
        assertEquals("account-2", state.defaultAccountId)
        assertTrue(state.accounts.single().isDefault)
    }

    @Test
    fun `ignores active or default changes for an unknown account`() {
        val state =
            assertSuccess(AccountRegistryMutations.add(AccountRegistryState(), account(1)))

        assertEquals(state, AccountRegistryMutations.setActive(state, "missing"))
        assertEquals(state, AccountRegistryMutations.setDefault(state, "missing"))
    }

    private fun account(index: Int): AccountSummary = AccountSummary(
        id = "account-$index",
        serverUrl = "https://mail$index.example.com",
        username = "person$index@example.com",
        displayName = "Person $index",
        email = "person$index@example.com",
        lastLoginAtEpochMillis = index.toLong(),
        isConnected = true,
        hasError = false,
    )

    private fun assertSuccess(result: AppResult<AccountRegistryState>): AccountRegistryState =
        when (result) {
            is AppResult.Success -> result.value
            is AppResult.Failure -> fail("Expected success, got ${result.error}")
        }
}
