package dev.kosslan.mail

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import dev.kosslan.mail.core.model.ThemeMode
import dev.kosslan.mail.core.ui.MailTheme
import dev.kosslan.mail.feature.auth.AuthRoute

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    private var callbackUrl: String? by mutableStateOf(null)
    private var notificationIntent: Intent? by mutableStateOf(null)
    private var addingAccount: Boolean by mutableStateOf(false)
    private val appViewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        consumeIntent(intent)
        enableEdgeToEdge()
        setContent {
            MailAppContent()
        }
    }

    @Composable
    private fun MailAppContent() {
        val appState by appViewModel.state.collectAsStateWithLifecycle()
        val permissionLauncher =
            rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission(),
            ) {}
        val notificationTarget =
            notificationIntent?.let {
                DeepLinkValidator.validate(it, appState.connectedAccountIds)
            }
        RequestNotificationPermission(appState, permissionLauncher::launch)
        ClearInvalidNotificationTarget(appState, notificationTarget)
        LaunchedEffect(notificationTarget?.accountId) {
            notificationTarget?.accountId?.let(appViewModel::selectAccount)
        }
        val darkTheme =
            when (appState.appearance.theme) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
        MailTheme(
            darkTheme = darkTheme,
            fontSize = appState.appearance.fontSize,
            displayDensity = appState.appearance.density,
        ) {
            AppDestination(
                appState = appState,
                notificationTarget = notificationTarget,
            )
        }
    }

    @Composable
    private fun AppDestination(appState: AppUiState, notificationTarget: NotificationTarget?) {
        val accountId = notificationTarget?.accountId ?: appState.connectedAccountId
        when {
            accountId == null ->
                AuthRoute(
                    callbackUrl = callbackUrl,
                    onCallbackConsume = { callbackUrl = null },
                )

            addingAccount -> {
                BackHandler { addingAccount = false }
                AuthRoute(
                    callbackUrl = callbackUrl,
                    onCallbackConsume = { callbackUrl = null },
                    onAccountConnect = { newAccountId ->
                        addingAccount = false
                        appViewModel.selectAccount(newAccountId)
                    },
                )
            }

            else ->
                AccountNavHost(
                    appState = appState,
                    accountId = accountId,
                    notificationTarget = notificationTarget,
                    onAccountSelect = appViewModel::selectAccount,
                    onAddAccount = { addingAccount = true },
                    onNotificationConsume = { notificationIntent = null },
                )
        }
    }

    @Composable
    private fun RequestNotificationPermission(
        appState: AppUiState,
        launchPermission: (String) -> Unit,
    ) {
        val currentLaunchPermission by rememberUpdatedState(launchPermission)
        LaunchedEffect(appState.connectedAccountId) {
            if (
                appState.connectedAccountId != null &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    this@MainActivity,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                currentLaunchPermission(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    @Composable
    private fun ClearInvalidNotificationTarget(
        appState: AppUiState,
        notificationTarget: NotificationTarget?,
    ) {
        LaunchedEffect(notificationIntent, appState.connectedAccountIds) {
            if (
                notificationIntent != null &&
                appState.connectedAccountIds.isNotEmpty() &&
                notificationTarget == null
            ) {
                notificationIntent = null
            }
        }
    }

    override fun onStart() {
        super.onStart()
        appViewModel.onForeground()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeIntent(intent)
    }

    private fun consumeIntent(intent: Intent) {
        callbackUrl = DeepLinkValidator.validateAuthCallback(intent.dataString)
        intent.data = null
        if (intent.hasExtra(EXTRA_NOTIFICATION_ACCOUNT_ID)) {
            notificationIntent = Intent(intent)
        }
    }
}
