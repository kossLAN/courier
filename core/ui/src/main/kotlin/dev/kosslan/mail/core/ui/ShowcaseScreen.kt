package dev.kosslan.mail.core.ui

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

/**
 * Displays the phase-zero design tokens and reusable Material components.
 *
 * @param modifier modifier applied to the root scaffold.
 */
@Composable
public fun ShowcaseScreen(modifier: Modifier = Modifier) {
    Scaffold(modifier = modifier.fillMaxSize()) { innerPadding ->
        ShowcaseContent(innerPadding)
    }
}

@Composable
private fun ShowcaseContent(innerPadding: PaddingValues) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(innerPadding)
                .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.design_showcase_app_title),
            style = MaterialTheme.typography.headlineLarge,
        )
        Text(
            text = stringResource(R.string.design_showcase_description),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyLarge,
        )
        TokenCard()
        Button(
            modifier = Modifier.fillMaxWidth(),
            onClick = {},
        ) {
            Text(stringResource(R.string.design_showcase_primary_action))
        }
        OutlinedButton(
            modifier = Modifier.fillMaxWidth(),
            onClick = {},
        ) {
            Text(stringResource(R.string.design_showcase_secondary_action))
        }
    }
}

@Composable
private fun TokenCard(modifier: Modifier = Modifier) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.design_showcase_card_title),
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = stringResource(R.string.design_showcase_card_body),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

@Preview(name = "Showcase light", showBackground = true)
@Composable
private fun ShowcaseLightPreview() {
    MailTheme(darkTheme = false) {
        ShowcaseScreen()
    }
}

@Preview(
    name = "Showcase dark",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun ShowcaseDarkPreview() {
    MailTheme(darkTheme = true) {
        ShowcaseScreen()
    }
}
