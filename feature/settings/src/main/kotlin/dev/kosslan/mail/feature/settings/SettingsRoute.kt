package dev.kosslan.mail.feature.settings

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.kosslan.mail.core.model.AppIcon

/**
 * Hosts the settings hub and persisted preference panes.
 *
 * [onAppIconChange] is supplied by the application module because swapping the launcher icon
 * means toggling activity aliases that only `app` declares.
 */
@Composable
public fun SettingsRoute(
    accountId: String,
    onBack: () -> Unit,
    onAddAccount: () -> Unit = {},
    onAppIconChange: (AppIcon) -> Unit = {},
    preferenceViewModel: PreferenceSettingsViewModel = hiltViewModel(),
) {
    var pane by remember { mutableStateOf<SettingsPane?>(null) }
    val preferenceState by preferenceViewModel.state.collectAsStateWithLifecycle()
    // The effect collector outlives recomposition; keying it on the callback would drop
    // in-flight effects every time the caller passes a fresh lambda.
    val applyAppIcon by rememberUpdatedState(onAppIconChange)

    BackHandler { if (pane == null) onBack() else pane = null }
    LaunchedEffect(accountId) {
        preferenceViewModel.onAction(PreferenceSettingsAction.AccountChanged(accountId))
    }
    LaunchedEffect(preferenceViewModel) {
        preferenceViewModel.effects.collect { effect ->
            when (effect) {
                is PreferenceSettingsEffect.ApplyLanguage ->
                    AppLocaleController.apply(effect.languageTag)

                is PreferenceSettingsEffect.ApplyAppIcon -> applyAppIcon(effect.icon)
            }
        }
    }

    when (val selected = pane) {
        null -> SettingsScreen(onBack = onBack, onOpenPane = { pane = it })

        SettingsPane.ACCOUNTS ->
            AccountsSettingsRoute(onBack = { pane = null }, onAddAccount = onAddAccount)

        SettingsPane.FILTERS ->
            FilterSettingsRoute(accountId = accountId, onBack = { pane = null })

        SettingsPane.SECURITY ->
            AccountSecurityRoute(accountId = accountId, onBack = { pane = null })

        SettingsPane.ABOUT_DATA -> AboutDataSettingsPane(onBack = { pane = null })

        else ->
            PreferenceSettingsPane(
                pane = selected,
                state = preferenceState,
                onBack = { pane = null },
                onAction = preferenceViewModel::onAction,
            )
    }
}

@Composable
private fun PreferenceSettingsPane(
    pane: SettingsPane,
    state: PreferenceSettingsUiState,
    onBack: () -> Unit,
    onAction: (PreferenceSettingsAction) -> Unit,
) {
    val apply: (SettingsMutation) -> Unit = {
        onAction(PreferenceSettingsAction.Apply(it))
    }
    val dismissError = { onAction(PreferenceSettingsAction.DismissError) }
    when (pane) {
        SettingsPane.GENERAL ->
            GeneralSettingsPane(
                settings = state.settings,
                onBack = onBack,
                onApply = apply,
                hasError = state.hasError,
                onDismissError = dismissError,
                onLanguageChange = {
                    onAction(PreferenceSettingsAction.LanguageChanged(it))
                },
            )

        SettingsPane.NOTIFICATIONS ->
            NotificationPane(state, onBack, apply, dismissError)

        SettingsPane.CALENDAR ->
            CalendarSettingsPane(state.settings, onBack, apply, state.hasError, dismissError)

        SettingsPane.APPEARANCE ->
            AppearanceSettingsPane(
                settings = state.settings,
                onBack = onBack,
                onApply = apply,
                hasError = state.hasError,
                onDismissError = dismissError,
                onAppIconChange = {
                    onAction(PreferenceSettingsAction.AppIconChanged(it))
                },
            )

        SettingsPane.LAYOUT ->
            LayoutSettingsPane(state.settings, onBack, apply, state.hasError, dismissError)

        SettingsPane.READING ->
            ReadingSettingsPane(state.settings, onBack, apply, state.hasError, dismissError)

        SettingsPane.COMPOSING ->
            ComposingSettingsPane(state.settings, onBack, apply, state.hasError, dismissError)

        SettingsPane.DOWNLOADS ->
            DownloadsSettingsPane(state.settings, onBack, apply, state.hasError, dismissError)

        SettingsPane.CONTENT_SENDERS ->
            ContentSendersSettingsPane(state.settings, onBack, apply, state.hasError, dismissError)

        SettingsPane.ACCOUNTS,
        SettingsPane.FILTERS,
        SettingsPane.SECURITY,
        SettingsPane.ABOUT_DATA,
        -> Unit
    }
}

@Composable
private fun NotificationPane(
    state: PreferenceSettingsUiState,
    onBack: () -> Unit,
    onApply: (SettingsMutation) -> Unit,
    onDismissError: () -> Unit,
) {
    val context = LocalContext.current
    var systemNotificationsEnabled by remember { mutableStateOf(context.notificationsEnabled()) }
    // The OS switch is flipped outside the app, so the only reliable moment to
    // re-read it is when this pane comes back to the foreground.
    LifecycleResumeEffect(context) {
        systemNotificationsEnabled = context.notificationsEnabled()
        onPauseOrDispose {}
    }
    NotificationSettingsPane(
        settings = state.settings,
        onBack = onBack,
        onApply = onApply,
        hasError = state.hasError,
        onDismissError = onDismissError,
        systemNotificationsEnabled = systemNotificationsEnabled,
        onOpenSystemSettings = {
            context.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
            )
        },
    )
}

private fun Context.notificationsEnabled(): Boolean =
    getSystemService(NotificationManager::class.java).areNotificationsEnabled()
