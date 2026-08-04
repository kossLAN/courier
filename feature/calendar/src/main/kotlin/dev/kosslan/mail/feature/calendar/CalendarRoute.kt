package dev.kosslan.mail.feature.calendar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.kosslan.mail.core.model.CalendarEvent
import dev.kosslan.mail.feature.calendar.editor.CalendarEditorDialog
import dev.kosslan.mail.feature.calendar.editor.CalendarScopeDialog
import dev.kosslan.mail.feature.calendar.event.CalendarEventDialog

/** Hosts the cache-first Calendar surface spanning every connected account. */
@Composable
public fun CalendarRoute(onBack: () -> Unit, viewModel: CalendarViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val today by viewModel.today.collectAsStateWithLifecycle()
    var selectedEvent by remember { mutableStateOf<CalendarEvent?>(null) }
    CalendarPlatformEffects(
        effects = viewModel.effects,
        onOpenEvent = { selectedEvent = it },
        onImport = { bytes, calendar ->
            viewModel.onAction(CalendarAction.ImportSelected(bytes, calendar))
        },
        onImportFailure = { viewModel.onAction(CalendarAction.ImportFailed) },
    )
    CalendarScreen(
        state = state,
        today = today,
        onAction = viewModel::onAction,
        onBack = onBack,
    )
    selectedEvent?.let { event ->
        CalendarEventDialog(
            event = event,
            calendar =
                state.calendars.firstOrNull { calendar ->
                    calendar.key in event.calendarKeys
                },
            display = state.display,
            onEdit = {
                selectedEvent = null
                viewModel.onAction(CalendarAction.EditRequested(event))
            },
            onRsvp = { status ->
                selectedEvent = null
                viewModel.onAction(CalendarAction.RsvpRequested(event, status))
            },
            onDismiss = { selectedEvent = null },
        )
    }
    state.editor?.let { editor ->
        CalendarEditorDialog(
            editor = editor,
            calendars = state.calendars,
            isSaving = state.isMutating,
            onAction = viewModel::onAction,
            display = state.display,
            // The screen snackbar sits behind this modal sheet, so a save
            // failure has to surface inside the form to be seen at all.
            error = state.error,
        )
    }
    state.scopeRequest?.let { request ->
        CalendarScopeDialog(request = request, onAction = viewModel::onAction)
    }
}
