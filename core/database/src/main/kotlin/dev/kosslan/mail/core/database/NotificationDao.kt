package dev.kosslan.mail.core.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

@Entity(
    tableName = "notified_emails",
    indices = [Index("notifiedAtEpochMillis")],
)
internal data class NotifiedEmailEntity(
    @PrimaryKey val emailId: String,
    val notifiedAtEpochMillis: Long,
)

@Dao
internal interface NotificationDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(email: NotifiedEmailEntity): Long

    @Query("DELETE FROM notified_emails WHERE notifiedAtEpochMillis < :beforeEpochMillis")
    suspend fun prune(beforeEpochMillis: Long)
}
