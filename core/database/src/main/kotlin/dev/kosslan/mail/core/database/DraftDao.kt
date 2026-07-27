package dev.kosslan.mail.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
internal interface DraftDao {
    @Query("SELECT * FROM drafts ORDER BY updatedAtEpochMillis DESC, id ASC")
    fun observeAll(): Flow<List<DraftEntity>>

    @Query("SELECT * FROM drafts WHERE id = :id")
    suspend fun draft(id: String): DraftEntity?

    @Query(
        """
        SELECT * FROM drafts
        WHERE pendingSendAtEpochMillis IS NOT NULL
        ORDER BY pendingSendAtEpochMillis ASC, id ASC
        """,
    )
    suspend fun pending(): List<DraftEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(draft: DraftEntity)

    @Query("DELETE FROM drafts WHERE id = :id")
    suspend fun delete(id: String)
}
