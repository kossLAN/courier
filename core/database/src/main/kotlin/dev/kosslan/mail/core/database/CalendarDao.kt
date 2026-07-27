package dev.kosslan.mail.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
internal abstract class CalendarDao {
    @Query(
        """
        SELECT * FROM calendars
        ORDER BY isDefault DESC, sortOrder ASC, name COLLATE NOCASE ASC, accountId ASC, id ASC
        """,
    )
    abstract fun observeCalendars(): Flow<List<CalendarEntity>>

    @Query("DELETE FROM calendars WHERE accountId = :accountId")
    protected abstract suspend fun deleteCalendars(accountId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun insertCalendars(calendars: List<CalendarEntity>)

    @Transaction
    open suspend fun replaceCalendars(accountId: String, calendars: List<CalendarEntity>) {
        deleteCalendars(accountId)
        insertCalendars(calendars)
    }
}

@Dao
internal abstract class CalendarEventDao {
    @Query(
        """
        SELECT * FROM calendar_events
        ORDER BY start ASC, title COLLATE NOCASE ASC, accountId ASC, id ASC
        """,
    )
    abstract fun observeEvents(): Flow<List<CalendarEventEntity>>

    @Query("SELECT * FROM calendar_events WHERE accountId = :accountId AND id = :id")
    abstract suspend fun event(accountId: String, id: String): CalendarEventEntity?

    @Query("DELETE FROM calendar_events WHERE accountId = :accountId")
    protected abstract suspend fun deleteEvents(accountId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun insertEvents(events: List<CalendarEventEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertEvent(event: CalendarEventEntity)

    @Query("DELETE FROM calendar_events WHERE accountId = :accountId AND id = :id")
    abstract suspend fun deleteEvent(accountId: String, id: String)

    @Transaction
    open suspend fun replaceEvents(accountId: String, events: List<CalendarEventEntity>) {
        deleteEvents(accountId)
        insertEvents(events)
    }
}
