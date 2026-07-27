package dev.kosslan.mail.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
internal abstract class EmailQueryDao {
    @Query(
        """
        SELECT emails.*
        FROM email_query_pages
        INNER JOIN emails ON emails.id = email_query_pages.emailId
        WHERE email_query_pages.mailboxId = :mailboxId
        ORDER BY email_query_pages.ordinal ASC
        """,
    )
    abstract fun observeRows(mailboxId: String): Flow<List<EmailPageRow>>

    @Query("SELECT * FROM email_query_states WHERE mailboxId = :mailboxId")
    abstract fun observeState(mailboxId: String): Flow<EmailQueryStateEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun upsertEmails(emails: List<EmailEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun insertRows(rows: List<EmailQueryPageEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun upsertState(state: EmailQueryStateEntity)

    @Query("DELETE FROM email_query_pages WHERE mailboxId = :mailboxId")
    protected abstract suspend fun deleteQuery(mailboxId: String)

    @Query(
        """
        DELETE FROM email_query_pages
        WHERE mailboxId = :mailboxId AND ordinal >= :start AND ordinal < :endExclusive
        """,
    )
    protected abstract suspend fun deleteRange(mailboxId: String, start: Int, endExclusive: Int)

    @Query(
        """
        DELETE FROM email_query_pages
        WHERE mailboxId = :mailboxId AND ordinal >= :total
        """,
    )
    protected abstract suspend fun trim(mailboxId: String, total: Int)

    @Transaction
    open suspend fun replacePage(
        mailboxId: String,
        position: Int,
        emails: List<EmailEntity>,
        queryState: String,
        total: Int,
    ) {
        require(position >= 0) { "position must be non-negative" }
        require(total >= 0) { "total must be non-negative" }
        upsertEmails(emails)
        if (position == 0) {
            deleteQuery(mailboxId)
        } else {
            deleteRange(mailboxId, position, position + emails.size)
        }
        insertRows(emails.toQueryRows(mailboxId, position, queryState, total))
        trim(mailboxId, total)
        upsertState(EmailQueryStateEntity(mailboxId, queryState, total))
    }
}

private fun List<EmailEntity>.toQueryRows(
    mailboxId: String,
    position: Int,
    queryState: String,
    total: Int,
): List<EmailQueryPageEntity> = mapIndexed { index, email ->
    EmailQueryPageEntity(
        mailboxId = mailboxId,
        emailId = email.id,
        ordinal = position + index,
        queryState = queryState,
        total = total,
    )
}
