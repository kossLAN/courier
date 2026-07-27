package dev.kosslan.mail.core.datastore

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.model.AccountRegistryState
import dev.kosslan.mail.core.model.AccountSummary
import dev.kosslan.mail.core.model.MAX_ACCOUNTS

internal object AccountRegistryMutations {
    fun add(
        state: AccountRegistryState,
        account: AccountSummary,
    ): AppResult<AccountRegistryState> {
        val existingIndex = state.accounts.indexOfFirst { it.id == account.id }
        return when {
            existingIndex >= 0 -> updateExisting(state, account, existingIndex)
            state.accounts.size >= MAX_ACCOUNTS -> AppResult.Failure(AppError.Conflict())
            else -> append(state, account)
        }
    }

    private fun updateExisting(
        state: AccountRegistryState,
        account: AccountSummary,
        existingIndex: Int,
    ): AppResult<AccountRegistryState> {
        val existing = state.accounts[existingIndex]
        val accounts =
            state.accounts.toMutableList().apply {
                this[existingIndex] = account.copy(isDefault = existing.isDefault)
            }
        return AppResult.Success(state.copy(accounts = accounts))
    }

    private fun append(
        state: AccountRegistryState,
        account: AccountSummary,
    ): AppResult<AccountRegistryState> {
        val isFirst = state.accounts.isEmpty()
        return AppResult.Success(
            state.copy(
                accounts = state.accounts + account.copy(isDefault = isFirst),
                activeAccountId = state.activeAccountId ?: account.id,
                defaultAccountId = if (isFirst) account.id else state.defaultAccountId,
            ),
        )
    }

    fun remove(state: AccountRegistryState, accountId: String): AccountRegistryState {
        if (state.accounts.none { it.id == accountId }) {
            return state
        }
        val remaining = state.accounts.filterNot { it.id == accountId }
        val defaultAccountId =
            if (state.defaultAccountId == accountId) {
                remaining.firstOrNull()?.id
            } else {
                state.defaultAccountId
            }
        return state.copy(
            accounts =
                remaining.map {
                    it.copy(isDefault = it.id == defaultAccountId)
                },
            activeAccountId =
                if (state.activeAccountId == accountId) {
                    remaining.firstOrNull()?.id
                } else {
                    state.activeAccountId
                },
            defaultAccountId = defaultAccountId,
        )
    }

    fun setActive(state: AccountRegistryState, accountId: String): AccountRegistryState =
        if (state.accounts.any { it.id == accountId }) {
            state.copy(activeAccountId = accountId)
        } else {
            state
        }

    fun setDefault(state: AccountRegistryState, accountId: String): AccountRegistryState =
        if (state.accounts.any { it.id == accountId }) {
            state.copy(
                accounts = state.accounts.map { it.copy(isDefault = it.id == accountId) },
                defaultAccountId = accountId,
            )
        } else {
            state
        }

    fun updateConnection(
        state: AccountRegistryState,
        accountId: String,
        isConnected: Boolean,
        errorMessage: String?,
    ): AccountRegistryState = state.copy(
        accounts =
            state.accounts.map { account ->
                if (account.id == accountId) {
                    account.copy(
                        isConnected = isConnected,
                        hasError = errorMessage != null,
                        errorMessage = errorMessage,
                    )
                } else {
                    account
                }
            },
    )
}
