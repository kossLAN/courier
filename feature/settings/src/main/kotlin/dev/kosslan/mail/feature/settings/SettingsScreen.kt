package dev.kosslan.mail.feature.settings

import android.content.res.Configuration
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.ui.CompactAppHeader
import dev.kosslan.mail.core.ui.MailTheme
import dev.kosslan.mail.core.ui.R as CoreUiR
import dev.kosslan.mail.core.ui.materialGroupShape

@Composable
internal fun SettingsScreen(
    onBack: () -> Unit,
    onOpenPane: (SettingsPane) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = { SettingsTopBar(R.string.settings_title, onBack) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            SettingsGroup.entries.forEach { group ->
                val panes = SettingsPane.entries.filter { it.group == group }
                item(key = "header-$group") {
                    Text(
                        text = stringResource(group.titleResource),
                        modifier =
                            Modifier.padding(
                                start = 20.dp,
                                end = 20.dp,
                                top = 20.dp,
                                bottom = 8.dp,
                            ),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                itemsIndexed(
                    items = panes,
                    key = { _, pane -> pane.name },
                ) { index, pane ->
                    SettingsPaneRow(
                        pane = pane,
                        onClick = { onOpenPane(pane) },
                        modifier =
                            Modifier.padding(
                                start = 12.dp,
                                end = 12.dp,
                                bottom = if (index == panes.lastIndex) 0.dp else 2.dp,
                            ),
                        shape = materialGroupShape(index, panes.size),
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsPaneRow(
    pane: SettingsPane,
    onClick: () -> Unit,
    shape: androidx.compose.ui.graphics.Shape,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        ListItem(
            headlineContent = { Text(stringResource(pane.titleResource)) },
            supportingContent = {
                Text(stringResource(pane.descriptionResource))
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
    }
}

@Composable
internal fun SettingsTopBar(
    titleResource: Int,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CompactAppHeader(
        title = stringResource(titleResource),
        navigationIcon = CoreUiR.drawable.ic_app_arrow_back,
        navigationDescription = stringResource(R.string.settings_back),
        onNavigationClick = onBack,
        modifier = modifier,
    )
}

@Preview(name = "Settings light", showBackground = true)
@Preview(
    name = "Settings dark",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun SettingsScreenPreview() {
    MailTheme {
        SettingsScreen(onBack = {}, onOpenPane = {})
    }
}
