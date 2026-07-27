package dev.kosslan.mail.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
internal abstract class MailboxDao {
    @Query(
        """
        SELECT * FROM mailboxes
        ORDER BY sortOrder ASC, name COLLATE NOCASE ASC, id ASC
        """,
    )
    abstract fun observeAll(): Flow<List<MailboxEntity>>

    @Query("DELETE FROM mailboxes")
    protected abstract suspend fun deleteAll()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun insertAll(mailboxes: List<MailboxEntity>)

    @Transaction
    open suspend fun replaceAll(mailboxes: List<MailboxEntity>) {
        deleteAll()
        insertAll(mailboxes)
    }
}
