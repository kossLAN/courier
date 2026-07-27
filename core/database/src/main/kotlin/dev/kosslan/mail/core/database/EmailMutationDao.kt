package dev.kosslan.mail.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

@Dao
@Suppress("TooManyFunctions") // Shared DAO preserves atomic mutations.
internal abstract class EmailMutationDao {
    @Query("SELECT * FROM emails WHERE id = :emailId")
    protected abstract suspend fun email(emailId: String): EmailEntity?

    @Query("SELECT * FROM email_bodies WHERE emailId = :emailId")
    protected abstract suspend fun body(emailId: String): EmailBodyEntity?

    @Query(
        """
        SELECT * FROM email_query_pages
        WHERE emailId = :emailId
        ORDER BY mailboxId
        """,
    )
    protected abstract suspend fun queryMemberships(emailId: String): List<EmailQueryPageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun upsertEmail(email: EmailEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun upsertBody(body: EmailBodyEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun upsertQueryMembership(row: EmailQueryPageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun upsertQueryState(state: EmailQueryStateEntity)

    @Query("UPDATE emails SET keywordsJson = :keywordsJson WHERE id = :emailId")
    abstract suspend fun updateKeywords(emailId: String, keywordsJson: String)

    @Query("UPDATE emails SET mailboxIdsJson = :mailboxIdsJson WHERE id = :emailId")
    protected abstract suspend fun updateMailboxIds(emailId: String, mailboxIdsJson: String)

    @Query("SELECT mailboxId FROM email_query_pages WHERE emailId = :emailId")
    protected abstract suspend fun queryMailboxes(emailId: String): List<String>

    @Query(
        "DELETE FROM email_query_pages WHERE emailId = :emailId AND mailboxId = :mailboxId",
    )
    protected abstract suspend fun removeQueryMembership(emailId: String, mailboxId: String)

    @Query(
        """
        UPDATE email_query_states
        SET total = CASE WHEN total > 0 THEN total - 1 ELSE 0 END
        WHERE mailboxId = :mailboxId
        """,
    )
    protected abstract suspend fun decrementTotal(mailboxId: String)

    @Query("DELETE FROM email_query_pages WHERE emailId = :emailId")
    protected abstract suspend fun removeFromQueries(emailId: String)

    @Query("DELETE FROM email_bodies WHERE emailId = :emailId")
    protected abstract suspend fun deleteBody(emailId: String)

    @Query("DELETE FROM emails WHERE id = :emailId")
    protected abstract suspend fun deleteEmailRow(emailId: String)

    @Query("SELECT state FROM sync_state WHERE collection = :collection")
    abstract suspend fun syncState(collection: String): String?

    @Query(
        """
        INSERT OR REPLACE INTO sync_state (collection, state)
        VALUES (:collection, :state)
        """,
    )
    abstract suspend fun setSyncState(collection: String, state: String)

    @Transaction
    open suspend fun snapshot(emailId: String): EmailMutationSnapshotEntity? {
        val email = email(emailId) ?: return null
        return EmailMutationSnapshotEntity(
            email = email,
            body = body(emailId),
            queryMemberships = queryMemberships(emailId),
        )
    }

    @Transaction
    open suspend fun restore(snapshot: EmailMutationSnapshotEntity) {
        upsertEmail(snapshot.email)
        snapshot.body?.let { body -> upsertBody(body) }
        snapshot.queryMemberships.forEach { membership ->
            upsertQueryMembership(membership)
            upsertQueryState(
                EmailQueryStateEntity(
                    mailboxId = membership.mailboxId,
                    queryState = membership.queryState,
                    total = membership.total,
                ),
            )
        }
    }

    @Transaction
    open suspend fun updateMailboxes(emailId: String, mailboxIds: Set<String>) {
        updateMailboxIds(emailId, mailboxIds.toJsonArray())
        queryMailboxes(emailId)
            .filterNot(mailboxIds::contains)
            .forEach { mailboxId ->
                removeQueryMembership(emailId, mailboxId)
                decrementTotal(mailboxId)
            }
    }

    @Transaction
    open suspend fun destroy(emailId: String) {
        queryMailboxes(emailId).forEach { mailboxId -> decrementTotal(mailboxId) }
        removeFromQueries(emailId)
        deleteBody(emailId)
        deleteEmailRow(emailId)
    }
}

internal data class EmailMutationSnapshotEntity(
    val email: EmailEntity,
    val body: EmailBodyEntity?,
    val queryMemberships: List<EmailQueryPageEntity>,
)

private fun Collection<String>.toJsonArray(): String = org.json.JSONArray(this).toString()
