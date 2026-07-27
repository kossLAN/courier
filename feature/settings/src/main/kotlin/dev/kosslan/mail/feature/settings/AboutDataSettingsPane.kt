package dev.kosslan.mail.feature.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

@Composable
internal fun AboutDataSettingsPane(onBack: () -> Unit) {
    PreferencePaneScaffold(
        titleResource = R.string.settings_about_data,
        onBack = onBack,
    ) {
        PreferenceSection(stringResource(R.string.settings_about_app)) {
            Text(
                text = stringResource(R.string.settings_app_license),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.settings_about_storage),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
