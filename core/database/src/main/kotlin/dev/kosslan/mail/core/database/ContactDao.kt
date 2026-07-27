package dev.kosslan.mail.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
internal abstract class ContactDao {
    @Query(
        """
        SELECT * FROM contact_cards
        ORDER BY sortName COLLATE NOCASE ASC, displayName COLLATE NOCASE ASC, accountId ASC, id ASC
        """,
    )
    abstract fun observeCards(): Flow<List<ContactCardEntity>>

    @Query("DELETE FROM contact_cards WHERE accountId = :accountId")
    protected abstract suspend fun deleteCards(accountId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun insertCards(cards: List<ContactCardEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertCard(card: ContactCardEntity)

    @Query("DELETE FROM contact_cards WHERE accountId = :accountId AND id IN (:ids)")
    abstract suspend fun deleteCards(accountId: String, ids: Set<String>)

    @Transaction
    open suspend fun replaceCards(accountId: String, cards: List<ContactCardEntity>) {
        deleteCards(accountId)
        insertCards(cards)
    }
}
