package dev.kosslan.mail.feature.calendar

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.calendar.CalendarRepository
import dev.kosslan.mail.core.model.Calendar
import dev.kosslan.mail.core.model.CalendarEvent
import dev.kosslan.mail.core.model.CalendarEventDraft
import dev.kosslan.mail.core.model.RecurrenceEditScope
import dev.kosslan.mail.feature.calendar.editor.EditorDraftResult
import dev.kosslan.mail.feature.calendar.editor.newCalendarEditor
import dev.kosslan.mail.feature.calendar.editor.toCalendarEditor
import dev.kosslan.mail.feature.calendar.editor.toDraft
import dev.kosslan.mail.feature.calendar.editor.withAllDay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Suppress("TooManyFunctions") // Coordinates one calendar editor and its write operations.
internal class CalendarMutationCoordinator(
    private val state: MutableStateFlow<CalendarUiState>,
    private val effects: SendChannel<CalendarEffect>,
    private val repository: () -> CalendarRepository?,
    private val scope: CoroutineScope,
) {
    fun handle(action: CalendarAction): Boolean = handleEditorField(action) ||
        handleRecurrenceField(action) ||
        handleEditorCommand(action) ||
        handleImport(action)

    private fun handleEditorField(action: CalendarAction): Boolean {
        when (action) {
            is CalendarAction.EditorTitleChanged -> edit { copy(title = action.value) }
            is CalendarAction.EditorDescriptionChanged -> edit { copy(description = action.value) }
            is CalendarAction.EditorLocationChanged -> edit { copy(location = action.value) }
            is CalendarAction.EditorDateChanged -> edit { copy(startDate = action.value) }
            is CalendarAction.EditorTimeChanged -> edit { copy(startTime = action.value) }
            is CalendarAction.EditorDurationChanged -> edit { copy(durationMinutes = action.value) }
            is CalendarAction.EditorAllDayChanged -> edit { withAllDay(action.value) }
            is CalendarAction.EditorCalendarChanged -> edit { copy(calendar = action.value) }
            is CalendarAction.EditorAttendeesChanged -> edit { copy(attendees = action.value) }
            is CalendarAction.EditorReminderChanged -> edit { copy(reminderMinutes = action.value) }
            is CalendarAction.EditorProgressChanged -> edit { copy(progress = action.value) }
            else -> return false
        }
        return true
    }

    private fun handleRecurrenceField(action: CalendarAction): Boolean {
        when (action) {
            is CalendarAction.EditorRecurrenceChanged ->
                edit { copy(recurrenceFrequency = action.value) }

            is CalendarAction.EditorRecurrenceIntervalChanged ->
                edit { copy(recurrenceInterval = action.value) }

            is CalendarAction.EditorRecurrenceWeekDayChanged ->
                edit {
                    copy(
                        recurrenceWeekDays =
                            recurrenceWeekDays.toggle(action.day, action.selected),
                    )
                }

            is CalendarAction.EditorRecurrenceMonthlyModeChanged ->
                edit { copy(recurrenceMonthlyMode = action.value) }

            is CalendarAction.EditorRecurrenceMonthDayChanged ->
                edit { copy(recurrenceMonthDay = action.value) }

            is CalendarAction.EditorRecurrenceNthChanged ->
                edit { copy(recurrenceNth = action.value) }

            is CalendarAction.EditorRecurrenceNthDayChanged ->
                edit { copy(recurrenceNthDay = action.value) }

            is CalendarAction.EditorRecurrenceMonthChanged ->
                edit { copy(recurrenceMonth = action.value) }

            is CalendarAction.EditorRecurrenceEndChanged ->
                edit { copy(recurrenceEnd = action.value) }

            is CalendarAction.EditorRecurrenceUntilChanged ->
                edit { copy(recurrenceUntilDate = action.value) }

            is CalendarAction.EditorRecurrenceCountChanged ->
                edit { copy(recurrenceCount = action.value) }

            else -> return false
        }
        return true
    }

    private fun handleEditorCommand(action: CalendarAction): Boolean {
        when (action) {
            is CalendarAction.CreateRequested -> openNew(action)
            is CalendarAction.EditRequested -> openEdit(action.event)
            CalendarAction.SaveEditor -> saveEditor()
            CalendarAction.DismissEditor -> dismissEditor()
            CalendarAction.DeleteRequested -> requestDelete()
            is CalendarAction.ScopeSelected -> executeScope(action.scope)
            CalendarAction.DismissScope -> state.update { it.copy(scopeRequest = null) }
            is CalendarAction.RsvpRequested -> rsvp(action)
            else -> return false
        }
        return true
    }

    private fun handleImport(action: CalendarAction): Boolean {
        when (action) {
            CalendarAction.ImportRequested -> requestImport()
            is CalendarAction.ImportSelected -> import(action)
            CalendarAction.ImportFailed -> state.update { it.copy(error = CalendarError.STORAGE) }
            else -> return false
        }
        return true
    }

    private fun openNew(action: CalendarAction.CreateRequested) {
        val calendar = state.value.defaultWritableCalendar()
        if (calendar == null) {
            state.update { it.copy(error = CalendarError.UNSUPPORTED) }
            return
        }
        state.update {
            it.copy(
                editor =
                    newCalendarEditor(
                        type = action.type,
                        calendar = calendar.key,
                        date = action.start?.toLocalDate() ?: it.selectedDate,
                        time = action.start?.toLocalTime(),
                    ),
                error = null,
            )
        }
    }

    private fun openEdit(event: CalendarEvent) {
        if (event.isReadOnly) {
            state.update { it.copy(error = CalendarError.UNSUPPORTED) }
            return
        }
        state.update { it.copy(editor = event.toCalendarEditor(), error = null) }
    }

    private fun edit(transform: CalendarEditorUiState.() -> CalendarEditorUiState) {
        state.update { current ->
            current.copy(editor = current.editor?.transform()?.copy(validationError = null))
        }
    }

    private fun dismissEditor() {
        state.update { it.copy(editor = null, scopeRequest = null) }
    }

    private fun saveEditor() {
        val editor = state.value.editor ?: return
        when (val result = editor.toDraft()) {
            is EditorDraftResult.Invalid ->
                state.update {
                    it.copy(editor = editor.copy(validationError = result.error))
                }

            is EditorDraftResult.Valid -> save(editor.original, result.draft)
        }
    }

    private fun save(event: CalendarEvent?, draft: CalendarEventDraft) {
        if (event == null) {
            mutate(
                block = { repository()?.createEvent(draft) ?: unavailable() },
                onSuccess = ::dismissEditor,
            )
        } else if (event.recurrence != null) {
            state.update {
                it.copy(
                    scopeRequest =
                        CalendarScopeRequest(event, draft, CalendarMutationKind.UPDATE),
                )
            }
        } else {
            update(event, draft, RecurrenceEditScope.ALL)
        }
    }

    private fun requestDelete() {
        val event = state.value.editor?.original ?: return
        if (event.recurrence == null) {
            delete(event, RecurrenceEditScope.ALL)
        } else {
            state.update {
                it.copy(
                    scopeRequest =
                        CalendarScopeRequest(event, null, CalendarMutationKind.DELETE),
                )
            }
        }
    }

    private fun executeScope(scope: RecurrenceEditScope) {
        val request = state.value.scopeRequest ?: return
        when (request.kind) {
            CalendarMutationKind.UPDATE ->
                update(request.event, checkNotNull(request.draft), scope)

            CalendarMutationKind.DELETE -> delete(request.event, scope)
        }
    }

    private fun update(
        event: CalendarEvent,
        draft: CalendarEventDraft,
        editScope: RecurrenceEditScope,
    ) {
        mutate(
            block = {
                repository()?.updateEvent(event, draft, editScope) ?: unavailable()
            },
            onSuccess = ::dismissEditor,
        )
    }

    private fun delete(event: CalendarEvent, editScope: RecurrenceEditScope) {
        mutate(
            block = { repository()?.deleteEvent(event, editScope) ?: unavailable() },
            onSuccess = ::dismissEditor,
        )
    }

    private fun rsvp(action: CalendarAction.RsvpRequested) {
        val participant = action.event.participants.firstOrNull { it.isCurrentUser }
        if (participant == null) {
            state.update { it.copy(error = CalendarError.SERVER) }
            return
        }
        mutate(
            block = {
                repository()?.rsvp(action.event, participant.id, action.status) ?: unavailable()
            },
        )
    }

    private fun requestImport() {
        val calendar = state.value.defaultWritableCalendar()
        if (calendar == null) {
            state.update { it.copy(error = CalendarError.UNSUPPORTED) }
        } else {
            effects.trySend(CalendarEffect.ChooseIcs(calendar.key))
        }
    }

    private fun import(action: CalendarAction.ImportSelected) {
        mutate(
            block = { repository()?.importIcs(action.bytes, action.calendar) ?: unavailable() },
        )
    }

    private fun <Value> mutate(block: suspend () -> AppResult<Value>, onSuccess: () -> Unit = {}) {
        scope.launch {
            state.update { it.copy(isMutating = true, error = null) }
            when (val result = block()) {
                is AppResult.Success -> onSuccess()

                is AppResult.Failure ->
                    state.update { it.copy(error = result.error.toCalendarError()) }
            }
            state.update { it.copy(isMutating = false) }
        }
    }
}

/**
 * Where a new item lands when the reader has not picked a calendar. Several
 * accounts contribute writable calendars, so an account's own default beats
 * whichever calendar merged first.
 */
private fun CalendarUiState.defaultWritableCalendar(): Calendar? =
    calendars.firstOrNull { it.mayWrite && it.isDefault } ?: calendars.firstOrNull { it.mayWrite }

private fun unavailable(): AppResult.Failure =
    AppResult.Failure(AppError.Storage("Calendar unavailable"))

private fun Set<String>.toggle(value: String, selected: Boolean): Set<String> =
    if (selected) this + value else this - value
