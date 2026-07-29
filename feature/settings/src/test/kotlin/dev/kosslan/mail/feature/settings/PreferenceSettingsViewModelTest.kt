package dev.kosslan.mail.feature.settings

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.settings.SettingsRepository
import dev.kosslan.mail.core.model.AccountSettingsOverrides
import dev.kosslan.mail.core.model.AppIcon
import dev.kosslan.mail.core.model.AppSettings
import dev.kosslan.mail.core.model.AppearanceSettings
import dev.kosslan.mail.core.model.CalendarSettings
import dev.kosslan.mail.core.model.MailboxDrawerWidth
import dev.kosslan.mail.core.model.ReadingSettings
import dev.kosslan.mail.core.model.ThemeMode
import dev.kosslan.mail.core.model.TimeFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PreferenceSettingsViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `account change observes effective persisted settings`() = runTest(dispatcher) {
        val repository =
            FakeSettingsRepository(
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
        val viewModel = PreferenceSettingsViewModel(repository)

        viewModel.onAction(PreferenceSettingsAction.AccountChanged("work"))
        advanceUntilIdle()

        assertFalse(viewModel.state.value.settings.reading.showPreview)
        assertFalse(viewModel.state.value.isLoading)
    }

    @Test
    fun `appearance changes are global and reading changes are account scoped`() =
        runTest(dispatcher) {
            val repository = FakeSettingsRepository()
            val viewModel = PreferenceSettingsViewModel(repository)
            viewModel.onAction(PreferenceSettingsAction.AccountChanged("work"))
            advanceUntilIdle()

            viewModel.onAction(
                PreferenceSettingsAction.Apply(
                    SettingsMutation.Appearance(AppearanceSettings(theme = ThemeMode.DARK)),
                ),
            )
            viewModel.onAction(
                PreferenceSettingsAction.Apply(
                    SettingsMutation.Reading(ReadingSettings(showPreview = false)),
                ),
            )
            advanceUntilIdle()

            assertEquals(ThemeMode.DARK, repository.global.value.appearance.theme)
            assertFalse(repository.global.value.effectiveFor("work").reading.showPreview)
            assertTrue(repository.global.value.reading.showPreview)
        }

    // One drawer serves every account, so its width is chrome rather than an
    // account preference and has to land in the global document.
    @Test
    fun `mailbox drawer width is stored globally while an account is selected`() =
        runTest(dispatcher) {
            val repository = FakeSettingsRepository()
            val viewModel = PreferenceSettingsViewModel(repository)
            viewModel.onAction(PreferenceSettingsAction.AccountChanged("work"))
            advanceUntilIdle()

            viewModel.onAction(
                PreferenceSettingsAction.Apply(
                    SettingsMutation.Appearance(
                        AppearanceSettings(mailboxDrawerWidth = MailboxDrawerWidth.FULL),
                    ),
                ),
            )
            advanceUntilIdle()

            assertEquals(
                MailboxDrawerWidth.FULL,
                repository.global.value.appearance.mailboxDrawerWidth,
            )
            assertEquals(
                MailboxDrawerWidth.FULL,
                repository.global.value.effectiveFor("work").appearance.mailboxDrawerWidth,
            )
        }

    // The calendar spans every account, so a per-account replacement would be
    // written where nothing ever reads it back.
    @Test
    fun `calendar changes are global even while an account is selected`() = runTest(dispatcher) {
        val repository = FakeSettingsRepository()
        val viewModel = PreferenceSettingsViewModel(repository)
        viewModel.onAction(PreferenceSettingsAction.AccountChanged("work"))
        advanceUntilIdle()

        viewModel.onAction(
            PreferenceSettingsAction.Apply(
                SettingsMutation.Calendar(
                    CalendarSettings(firstDayOfWeek = 7, timeFormat = TimeFormat.TWELVE_HOUR),
                ),
            ),
        )
        advanceUntilIdle()

        val global = repository.global.value
        assertEquals(7, global.calendar.firstDayOfWeek)
        assertEquals(TimeFormat.TWELVE_HOUR, global.calendar.timeFormat)
        assertEquals(7, global.effectiveFor("work").calendar.firstDayOfWeek)
    }

    @Test
    fun `language is persisted before requesting the platform locale change`() =
        runTest(dispatcher) {
            val repository = FakeSettingsRepository()
            val viewModel = PreferenceSettingsViewModel(repository)
            val effect = async { viewModel.effects.first() }

            viewModel.onAction(PreferenceSettingsAction.LanguageChanged("ja"))
            advanceUntilIdle()

            assertEquals("ja", repository.global.value.general.languageTag)
            assertEquals(PreferenceSettingsEffect.ApplyLanguage("ja"), effect.await())
        }

    // Swapping the launcher alias before the write lands would leave the home screen
    // advertising an icon the settings do not agree with.
    @Test
    fun `app icon is persisted before requesting the launcher alias swap`() = runTest(dispatcher) {
        val repository = FakeSettingsRepository()
        val viewModel = PreferenceSettingsViewModel(repository)
        val effect = async { viewModel.effects.first() }

        viewModel.onAction(PreferenceSettingsAction.AppIconChanged(AppIcon.WHITE))
        advanceUntilIdle()

        assertEquals(AppIcon.WHITE, repository.global.value.appearance.appIcon)
        assertEquals(PreferenceSettingsEffect.ApplyAppIcon(AppIcon.WHITE), effect.await())
    }
}

private class FakeSettingsRepository(initial: AppSettings = AppSettings()) : SettingsRepository {
    val global = MutableStateFlow(initial)

    override fun observeGlobal(): Flow<AppSettings> = global

    override fun observe(accountId: String): Flow<AppSettings> =
        global.map { it.effectiveFor(accountId) }

    override suspend fun update(transform: (AppSettings) -> AppSettings): AppResult<Unit> {
        global.value = transform(global.value)
        return AppResult.Success(Unit)
    }

    override suspend fun updateAccount(
        accountId: String,
        transform: (AccountSettingsOverrides) -> AccountSettingsOverrides,
    ): AppResult<Unit> {
        val current = global.value
        val existing = current.accountOverrides[accountId] ?: AccountSettingsOverrides()
        global.value =
            current.copy(
                accountOverrides = current.accountOverrides + (accountId to transform(existing)),
            )
        return AppResult.Success(Unit)
    }
}
