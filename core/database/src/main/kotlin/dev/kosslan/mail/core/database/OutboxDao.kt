package dev.kosslan.mail.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
internal abstract class OutboxDao {
    @Query("SELECT * FROM outbox_ops ORDER BY createdAtEpochMillis ASC, id ASC")
    abstract suspend fun all(): List<OutboxOperationEntity>

    @Query("SELECT COUNT(*) FROM outbox_ops")
    abstract fun observeCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun insertAll(entries: List<OutboxOperationEntity>)

    @Query("DELETE FROM outbox_ops")
    protected abstract suspend fun deleteAll()

    @Transaction
    open suspend fun replace(entries: List<OutboxOperationEntity>) {
        deleteAll()
        insertAll(entries)
    }
}
