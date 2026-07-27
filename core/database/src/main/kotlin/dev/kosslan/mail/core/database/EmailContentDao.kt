package dev.kosslan.mail.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
internal interface EmailContentDao {
    @Query("SELECT * FROM emails WHERE id = :id")
    suspend fun email(id: String): EmailEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEmailBody(body: EmailBodyEntity)

    @Query("SELECT * FROM email_bodies WHERE emailId = :emailId")
    suspend fun emailBody(emailId: String): EmailBodyEntity?

    @Query(
        """
        SELECT emailId,
            length(CAST(payloadJson AS BLOB)) +
                coalesce(length(CAST(sanitizedHtml AS BLOB)), 0) +
                coalesce(length(CAST(plainText AS BLOB)), 0) AS sizeBytes,
            cachedAtEpochMillis,
            lastAccessedAtEpochMillis
        FROM email_bodies
        ORDER BY lastAccessedAtEpochMillis
        """,
    )
    suspend fun emailBodyCacheEntries(): List<EmailBodyCacheRow>

    @Query("DELETE FROM email_bodies WHERE emailId = :emailId")
    suspend fun deleteEmailBody(emailId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertThread(thread: ThreadEntity)

    @Query("SELECT * FROM threads WHERE id = :id")
    suspend fun thread(id: String): ThreadEntity?
}

internal data class EmailBodyCacheRow(
    val emailId: String,
    val sizeBytes: Long,
    val cachedAtEpochMillis: Long,
    val lastAccessedAtEpochMillis: Long,
)
