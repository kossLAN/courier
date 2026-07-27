package dev.kosslan.mail.feature.calendar.event

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.kosslan.mail.core.model.Calendar
import dev.kosslan.mail.core.model.CalendarEvent
import dev.kosslan.mail.core.model.CalendarItemType
import dev.kosslan.mail.core.model.CalendarParticipationStatus
import dev.kosslan.mail.core.ui.R as CoreUiR
import dev.kosslan.mail.feature.calendar.CalendarDisplayConfig
import dev.kosslan.mail.feature.calendar.R
import dev.kosslan.mail.feature.calendar.clockLabel
import dev.kosslan.mail.feature.calendar.eventDateLabel
import java.time.ZoneId

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun CalendarEventDialog(
    event: CalendarEvent,
    calendar: Calendar?,
    display: CalendarDisplayConfig,
    onEdit: () -> Unit,
    onRsvp: (CalendarParticipationStatus) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        CalendarEventSheetContent(event, calendar, display, onEdit, onRsvp, onDismiss)
    }
}

@Composable
internal fun CalendarEventSheetContent(
    event: CalendarEvent,
    calendar: Calendar?,
    display: CalendarDisplayConfig,
    onEdit: () -> Unit,
    onRsvp: (CalendarParticipationStatus) -> Unit,
    onDismiss: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 28.dp),
    ) {
        CalendarEventHeader(event, onEdit, onDismiss)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        CalendarEventDetails(event, calendar, display, onRsvp)
    }
}

@Composable
private fun CalendarEventHeader(event: CalendarEvent, onEdit: () -> Unit, onDismiss: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onDismiss) {
            Icon(
                painter = painterResource(CoreUiR.drawable.ic_app_close),
                contentDescription = stringResource(R.string.calendar_close),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        if (!event.isReadOnly) {
            IconButton(onClick = onEdit) {
                Icon(
                    painter = painterResource(CoreUiR.drawable.ic_app_edit),
                    contentDescription = stringResource(R.string.calendar_edit),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun CalendarEventDetails(
    event: CalendarEvent,
    calendar: Calendar?,
    display: CalendarDisplayConfig,
    onRsvp: (CalendarParticipationStatus) -> Unit,
) {
    val zone = ZoneId.systemDefault()
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp)) {
        EventTitleRow(event, calendar)
        EventTime(event, display, zone)
        event.location?.takeIf(String::isNotBlank)?.let { location ->
            Text(
                text = location,
                modifier = Modifier.padding(start = 36.dp, top = 6.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        event.description?.takeIf(String::isNotBlank)?.let { description ->
            Text(
                text = description,
                modifier = Modifier.padding(start = 36.dp, top = 24.dp),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        EventMetadata(event, calendar)
        EventRsvp(event, onRsvp)
    }
}

@Composable
private fun EventTitleRow(event: CalendarEvent, calendar: Calendar?) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier =
                Modifier
                    .padding(top = 6.dp, end = 18.dp)
                    .size(18.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(calendar.displayColor(MaterialTheme.colorScheme.primary)),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = event.title,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Medium,
            )
            calendar?.let {
                Text(
                    text = it.name,
                    modifier = Modifier.padding(top = 4.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun EventTime(event: CalendarEvent, display: CalendarDisplayConfig, zone: ZoneId) {
    val locale = LocalLocale.current.platformLocale
    val start = event.startInstant.atZone(zone)
    val end = event.endInstant.atZone(zone)
    Column(modifier = Modifier.padding(start = 36.dp, top = 20.dp)) {
        Text(
            text =
                if (event.isAllDay) {
                    stringResource(R.string.calendar_all_day)
                } else if (start.toLocalDate() == end.toLocalDate()) {
                    stringResource(
                        R.string.calendar_single_day_time,
                        eventDateLabel(start, locale),
                        clockLabel(start, display, locale),
                        clockLabel(end, display, locale),
                    )
                } else {
                    stringResource(
                        R.string.calendar_time_range,
                        stringResource(
                            R.string.calendar_date_at_time,
                            eventDateLabel(start, locale),
                            clockLabel(start, display, locale),
                        ),
                        stringResource(
                            R.string.calendar_date_at_time,
                            eventDateLabel(end, locale),
                            clockLabel(end, display, locale),
                        ),
                    )
                },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyLarge,
        )
        if (event.isOccurrence) {
            Text(
                text = stringResource(R.string.calendar_repeating_event),
                modifier = Modifier.padding(top = 6.dp),
                color = MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun EventMetadata(event: CalendarEvent, calendar: Calendar?) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(start = 36.dp, top = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        event.reminderMinutesBefore.firstOrNull()?.let { minutes ->
            Text(
                text = stringResource(R.string.calendar_reminder_minutes, minutes),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (event.participants.isNotEmpty()) {
            Text(
                text =
                    pluralStringResource(
                        R.plurals.calendar_guest_count,
                        event.participants.size,
                        event.participants.size,
                    ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val progress = event.progress
        if (event.type == CalendarItemType.TASK && !progress.isNullOrBlank()) {
            Text(
                text = stringResource(R.string.calendar_task_progress, progress),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (calendar?.isShared == true) {
            Text(
                text = stringResource(R.string.calendar_shared),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun EventRsvp(event: CalendarEvent, onRsvp: (CalendarParticipationStatus) -> Unit) {
    val currentParticipant = event.participants.firstOrNull { it.isCurrentUser }
    if (currentParticipant != null && !currentParticipant.isOrganizer) {
        Column {
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = stringResource(R.string.calendar_rsvp),
                modifier = Modifier.padding(start = 36.dp),
                style = MaterialTheme.typography.labelLarge,
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 36.dp, top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RsvpButton(
                    label = stringResource(R.string.calendar_rsvp_accept),
                    onClick = { onRsvp(CalendarParticipationStatus.ACCEPTED) },
                    modifier = Modifier.weight(1f),
                )
                RsvpButton(
                    label = stringResource(R.string.calendar_rsvp_tentative),
                    onClick = { onRsvp(CalendarParticipationStatus.TENTATIVE) },
                    modifier = Modifier.weight(1f),
                )
                RsvpButton(
                    label = stringResource(R.string.calendar_rsvp_decline),
                    onClick = { onRsvp(CalendarParticipationStatus.DECLINED) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun RsvpButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    FilledTonalButton(onClick = onClick, modifier = modifier) {
        Text(label, maxLines = 1)
    }
}
