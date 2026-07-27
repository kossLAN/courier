package dev.kosslan.mail.core.data.calendar

import dev.kosslan.mail.core.database.AccountMailStore
import dev.kosslan.mail.core.database.StoredCalendar
import dev.kosslan.mail.core.database.StoredCalendarEvent
import kotlinx.coroutines.flow.Flow

internal interface CalendarStorage {
    fun observeCalendars(): Flow<List<StoredCalendar>>

    suspend fun replaceCalendars(accountId: String, calendars: List<StoredCalendar>)

    fun observeEvents(): Flow<List<StoredCalendarEvent>>

    suspend fun replaceEvents(accountId: String, events: List<StoredCalendarEvent>)

    suspend fun event(accountId: String, id: String): StoredCalendarEvent?

    suspend fun upsertEvent(event: StoredCalendarEvent)

    suspend fun deleteEvent(accountId: String, id: String)
}

internal class DatabaseCalendarStorage(private val store: AccountMailStore) : CalendarStorage {
    override fun observeCalendars(): Flow<List<StoredCalendar>> = store.observeCalendars()

    override suspend fun replaceCalendars(accountId: String, calendars: List<StoredCalendar>) {
        store.replaceCalendars(accountId, calendars)
    }

    override fun observeEvents(): Flow<List<StoredCalendarEvent>> = store.observeCalendarEvents()

    override suspend fun replaceEvents(accountId: String, events: List<StoredCalendarEvent>) {
        store.replaceCalendarEvents(accountId, events)
    }

    override suspend fun event(accountId: String, id: String): StoredCalendarEvent? =
        store.calendarEvent(accountId, id)

    override suspend fun upsertEvent(event: StoredCalendarEvent) {
        store.upsertCalendarEvent(event)
    }

    override suspend fun deleteEvent(accountId: String, id: String) {
        store.deleteCalendarEvent(accountId, id)
    }
}
