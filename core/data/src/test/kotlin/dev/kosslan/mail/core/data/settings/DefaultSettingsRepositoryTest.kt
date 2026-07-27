package dev.kosslan.mail.core.data.settings

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.datastore.AppSettingsStorage
import dev.kosslan.mail.core.model.AccountSettingsOverrides
import dev.kosslan.mail.core.model.AppSettings
import dev.kosslan.mail.core.model.ReadingSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DefaultSettingsRepositoryTest {
    @Test
    fun `observes effective settings for the selected account`() = runTest {
        val storage =
            FakeAppSettingsStorage(
                AppSettings(
                    accountOverrides =
                        mapOf(
                            "work" to
                                AccountSettingsOverrides(
                                    reading = ReadingSettings(showPreview = false),
                                ),
                        ),
                ),
            )
        val repository = DefaultSettingsRepository(storage)

        assertFalse(repository.observe("work").first().reading.showPreview)
        assertTrue(repository.observe("personal").first().reading.showPreview)
    }

    @Test
    fun `updates one account without changing global settings`() = runTest {
        val storage = FakeAppSettingsStorage()
        val repository = DefaultSettingsRepository(storage)

        repository.updateAccount("work") {
            it.copy(reading = ReadingSettings(showPreview = false))
        }

        assertFalse(repository.observe("work").first().reading.showPreview)
        assertTrue(repository.observeGlobal().first().reading.showPreview)
    }
}

private class FakeAppSettingsStorage(initial: AppSettings = AppSettings()) : AppSettingsStorage {
    private val mutableSettings = MutableStateFlow(initial)
    override val settings: Flow<AppSettings> = mutableSettings

    override suspend fun update(transform: (AppSettings) -> AppSettings): AppResult<Unit> {
        mutableSettings.value = transform(mutableSettings.value)
        return AppResult.Success(Unit)
    }

    override suspend fun updateAccount(
        accountId: String,
        transform: (AccountSettingsOverrides) -> AccountSettingsOverrides,
    ): AppResult<Unit> {
        val current = mutableSettings.value
        val override = current.accountOverrides[accountId] ?: AccountSettingsOverrides()
        mutableSettings.value =
            current.copy(
                accountOverrides = current.accountOverrides + (accountId to transform(override)),
            )
        return AppResult.Success(Unit)
    }

    override suspend fun removeAccount(accountId: String): AppResult<Unit> {
        mutableSettings.value =
            mutableSettings.value.copy(
                accountOverrides = mutableSettings.value.accountOverrides - accountId,
            )
        return AppResult.Success(Unit)
    }
}
