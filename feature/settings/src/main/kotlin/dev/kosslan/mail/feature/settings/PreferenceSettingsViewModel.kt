package dev.kosslan.mail.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.settings.SettingsRepository
import dev.kosslan.mail.core.model.AccountSettingsOverrides
import dev.kosslan.mail.core.model.AppIcon
import dev.kosslan.mail.core.model.AppSettings
import dev.kosslan.mail.core.model.AppearanceSettings
import dev.kosslan.mail.core.model.ArchiveSettings
import dev.kosslan.mail.core.model.CalendarSettings
import dev.kosslan.mail.core.model.ComposeSettings
import dev.kosslan.mail.core.model.DownloadSettings
import dev.kosslan.mail.core.model.FilterUiSettings
import dev.kosslan.mail.core.model.GeneralSettings
import dev.kosslan.mail.core.model.NotificationSettings
import dev.kosslan.mail.core.model.OfflineCacheSettings
import dev.kosslan.mail.core.model.PrivacySettings
import dev.kosslan.mail.core.model.ReadingSettings
import dev.kosslan.mail.core.model.SwipeSettings
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class PreferenceSettingsUiState(
    val accountId: String? = null,
    val settings: AppSettings = AppSettings(),
    val isLoading: Boolean = true,
    val hasError: Boolean = false,
)

internal sealed interface PreferenceSettingsAction {
    data class AccountChanged(val accountId: String) : PreferenceSettingsAction

    data class Apply(val mutation: SettingsMutation) : PreferenceSettingsAction

    data class LanguageChanged(val languageTag: String?) : PreferenceSettingsAction

    data class AppIconChanged(val icon: AppIcon) : PreferenceSettingsAction

    data object DismissError : PreferenceSettingsAction
}

internal sealed interface PreferenceSettingsEffect {
    data class ApplyLanguage(val languageTag: String?) : PreferenceSettingsEffect

    data class ApplyAppIcon(val icon: AppIcon) : PreferenceSettingsEffect
}

internal sealed interface SettingsMutation {
    data class General(val value: GeneralSettings) : SettingsMutation

    data class Appearance(val value: AppearanceSettings) : SettingsMutation

    data class Privacy(val value: PrivacySettings) : SettingsMutation

    data class Composing(val value: ComposeSettings) : SettingsMutation

    data class Reading(val value: ReadingSettings) : SettingsMutation

    data class Swipe(val value: SwipeSettings) : SettingsMutation

    data class Archive(val value: ArchiveSettings) : SettingsMutation

    data class Calendar(val value: CalendarSettings) : SettingsMutation

    data class Notifications(val value: NotificationSettings) : SettingsMutation

    data class Downloads(val value: DownloadSettings) : SettingsMutation

    data class OfflineCache(val value: OfflineCacheSettings) : SettingsMutation

    data class Filters(val value: FilterUiSettings) : SettingsMutation
}

@HiltViewModel
public class PreferenceSettingsViewModel @Inject internal constructor(
    private val repository: SettingsRepository,
) : ViewModel() {
    private val mutableState = MutableStateFlow(PreferenceSettingsUiState())
    private val effectChannel = Channel<PreferenceSettingsEffect>(Channel.BUFFERED)
    private var observation: Job? = null

    internal val state: StateFlow<PreferenceSettingsUiState> = mutableState.asStateFlow()
    internal val effects: Flow<PreferenceSettingsEffect> = effectChannel.receiveAsFlow()

    internal fun onAction(action: PreferenceSettingsAction) {
        when (action) {
            is PreferenceSettingsAction.AccountChanged -> observe(action.accountId)

            is PreferenceSettingsAction.Apply -> apply(action.mutation)

            is PreferenceSettingsAction.LanguageChanged -> changeLanguage(action.languageTag)

            is PreferenceSettingsAction.AppIconChanged -> changeAppIcon(action.icon)

            PreferenceSettingsAction.DismissError ->
                mutableState.update { it.copy(hasError = false) }
        }
    }

    private fun observe(accountId: String) {
        observation?.cancel()
        mutableState.update {
            it.copy(accountId = accountId, isLoading = true, hasError = false)
        }
        observation =
            viewModelScope.launch {
                repository.observe(accountId).collectLatest { settings ->
                    mutableState.update {
                        it.copy(settings = settings, isLoading = false)
                    }
                }
            }
    }

    private fun apply(mutation: SettingsMutation) {
        val accountId = state.value.accountId
        viewModelScope.launch {
            val result =
                if (mutation is SettingsMutation.General ||
                    mutation is SettingsMutation.Appearance ||
                    // The calendar spans every account, so a per-account
                    // replacement would be invisible to it.
                    mutation is SettingsMutation.Calendar
                ) {
                    repository.update { settings -> settings.applyGlobal(mutation) }
                } else if (accountId != null) {
                    repository.updateAccount(accountId) { overrides ->
                        overrides.applyAccount(mutation)
                    }
                } else {
                    return@launch
                }
            if (result is AppResult.Failure) {
                mutableState.update { it.copy(hasError = true) }
            }
        }
    }

    private fun changeLanguage(languageTag: String?) {
        viewModelScope.launch {
            when (
                repository.update { settings ->
                    settings.copy(general = settings.general.copy(languageTag = languageTag))
                }
            ) {
                is AppResult.Failure -> mutableState.update { it.copy(hasError = true) }

                is AppResult.Success ->
                    effectChannel.send(PreferenceSettingsEffect.ApplyLanguage(languageTag))
            }
        }
    }

    // The launcher alias is only swapped once the choice is durably stored, so a failed
    // write cannot leave the home screen showing an icon the settings no longer claim.
    private fun changeAppIcon(icon: AppIcon) {
        viewModelScope.launch {
            when (
                repository.update { settings ->
                    settings.copy(appearance = settings.appearance.copy(appIcon = icon))
                }
            ) {
                is AppResult.Failure -> mutableState.update { it.copy(hasError = true) }

                is AppResult.Success ->
                    effectChannel.send(PreferenceSettingsEffect.ApplyAppIcon(icon))
            }
        }
    }
}

// Exhaustive so a new mutation kind fails to compile instead of silently
// no-opping in whichever scope forgot its branch.
private fun AppSettings.applyGlobal(mutation: SettingsMutation): AppSettings = when (mutation) {
    is SettingsMutation.General -> copy(general = mutation.value)

    is SettingsMutation.Appearance -> copy(appearance = mutation.value)

    is SettingsMutation.Calendar -> copy(calendar = mutation.value)

    is SettingsMutation.Privacy,
    is SettingsMutation.Composing,
    is SettingsMutation.Reading,
    is SettingsMutation.Swipe,
    is SettingsMutation.Archive,
    is SettingsMutation.Notifications,
    is SettingsMutation.Downloads,
    is SettingsMutation.OfflineCache,
    is SettingsMutation.Filters,
    -> this
}

private fun AccountSettingsOverrides.applyAccount(
    mutation: SettingsMutation,
): AccountSettingsOverrides = when (mutation) {
    is SettingsMutation.Privacy -> copy(privacy = mutation.value)

    is SettingsMutation.Composing -> copy(composing = mutation.value)

    is SettingsMutation.Reading -> copy(reading = mutation.value)

    is SettingsMutation.Swipe -> copy(swipe = mutation.value)

    is SettingsMutation.Archive -> copy(archive = mutation.value)

    is SettingsMutation.Notifications -> copy(notifications = mutation.value)

    is SettingsMutation.Downloads -> copy(downloads = mutation.value)

    is SettingsMutation.OfflineCache -> copy(offlineCache = mutation.value)

    is SettingsMutation.Filters -> copy(filters = mutation.value)

    is SettingsMutation.General,
    is SettingsMutation.Appearance,
    is SettingsMutation.Calendar,
    -> this
}
