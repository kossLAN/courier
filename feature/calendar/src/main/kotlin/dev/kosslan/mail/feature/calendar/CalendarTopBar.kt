package dev.kosslan.mail.feature.calendar

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.model.CalendarItemType
import dev.kosslan.mail.core.ui.R as CoreUiR

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun CalendarTopBar(
    state: CalendarUiState,
    canWrite: Boolean,
    onBack: () -> Unit,
    onAction: (CalendarAction) -> Unit,
) {
    val drillTarget = drillUpTarget(state.view)
    TopAppBar(
        navigationIcon = {
            if (drillTarget == null) {
                IconButton(onClick = onBack) {
                    Icon(
                        painter = painterResource(CoreUiR.drawable.ic_app_arrow_back),
                        contentDescription =
                            stringResource(CoreUiR.string.app_back_to_navigation),
                    )
                }
            } else {
                IconButton(onClick = { onAction(CalendarAction.ViewSelected(drillTarget)) }) {
                    Icon(
                        painter = painterResource(CoreUiR.drawable.ic_app_chevron_left),
                        contentDescription = stringResource(R.string.calendar_back_to_month),
                    )
                }
            }
        },
        title = { CalendarTitleButton(state, onAction) },
        actions = {
            IconButton(onClick = { onAction(CalendarAction.Refresh) }) {
                Icon(
                    painter = painterResource(CoreUiR.drawable.ic_app_refresh),
                    contentDescription = stringResource(R.string.calendar_refresh),
                )
            }
            if (canWrite) {
                CalendarOverflowMenu(onAction)
            }
        },
    )
}

/** Month-and-year title that flips between the month grid and year overview. */
@Composable
private fun CalendarTitleButton(state: CalendarUiState, onAction: (CalendarAction) -> Unit) {
    val locale = LocalLocale.current.platformLocale
    val title =
        if (state.view == CalendarView.YEAR) {
            state.selectedDate.year.toString()
        } else {
            monthTitleLabel(state.selectedDate, locale)
        }
    Row(
        modifier =
            Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable {
                    onAction(
                        CalendarAction.ViewSelected(
                            if (state.view == CalendarView.MONTH) {
                                CalendarView.YEAR
                            } else {
                                CalendarView.MONTH
                            },
                        ),
                    )
                }.padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedContent(
            targetState = title,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "calendar-month",
        ) { text ->
            Text(
                text = text,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.titleLarge,
            )
        }
        Icon(
            painter = painterResource(CoreUiR.drawable.ic_app_arrow_drop_down),
            contentDescription = stringResource(R.string.calendar_open_year_view),
        )
    }
}

@Composable
private fun CalendarOverflowMenu(onAction: (CalendarAction) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                painter = painterResource(CoreUiR.drawable.ic_app_more_vert),
                contentDescription = stringResource(R.string.calendar_more_actions),
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            OverflowItem(
                label = R.string.calendar_new_task,
                icon = CoreUiR.drawable.ic_app_check_circle,
                action = CalendarAction.CreateRequested(CalendarItemType.TASK),
                onAction = onAction,
            ) { expanded = false }
            OverflowItem(
                label = R.string.calendar_import,
                icon = CoreUiR.drawable.ic_app_upload,
                action = CalendarAction.ImportRequested,
                onAction = onAction,
            ) { expanded = false }
        }
    }
}

@Composable
private fun OverflowItem(
    label: Int,
    icon: Int,
    action: CalendarAction,
    onAction: (CalendarAction) -> Unit,
    onDismiss: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(stringResource(label)) },
        leadingIcon = {
            Icon(painter = painterResource(icon), contentDescription = null)
        },
        onClick = {
            onDismiss()
            onAction(action)
        },
    )
}
