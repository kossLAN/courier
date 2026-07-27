package dev.kosslan.mail.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import dev.kosslan.mail.core.data.filter.FilterAction
import dev.kosslan.mail.core.data.filter.FilterActionType
import dev.kosslan.mail.core.data.filter.FilterComparator
import dev.kosslan.mail.core.data.filter.FilterCondition
import dev.kosslan.mail.core.data.filter.FilterConditionField
import dev.kosslan.mail.core.data.filter.FilterRule
import dev.kosslan.mail.core.data.filter.VacationSettings
import dev.kosslan.mail.core.ui.MailTheme
import org.junit.Rule
import org.junit.Test

class FilterSettingsScreenPaparazziTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)

    @Test
    fun `filters light`() {
        paparazzi.snapshot { SnapshotFilters(false) }
    }

    @Test
    fun `filters dark`() {
        paparazzi.snapshot { SnapshotFilters(true) }
    }
}

@Composable
private fun SnapshotFilters(darkTheme: Boolean) {
    CompositionLocalProvider(LocalInspectionMode provides true) {
        MailTheme(darkTheme = darkTheme) {
            FilterSettingsScreen(
                state = filterPreviewState(),
                snackbarHostState = androidx.compose.material3.SnackbarHostState(),
                onBack = {},
                onAction = {},
            )
        }
    }
}

internal fun filterPreviewState(): FilterSettingsUiState = FilterSettingsUiState(
    rules =
        listOf(
            FilterRule(
                id = "rule-1",
                name = "Project mail",
                conditions =
                    listOf(
                        FilterCondition(
                            FilterConditionField.SUBJECT,
                            FilterComparator.CONTAINS,
                            "Project",
                        ),
                    ),
                actions = listOf(FilterAction(FilterActionType.MOVE, "Projects")),
            ),
        ),
    vacationSupported = true,
    vacation =
        VacationSettings(
            isEnabled = true,
            subject = "Away",
            textBody = "I will reply when I return.",
        ),
)
