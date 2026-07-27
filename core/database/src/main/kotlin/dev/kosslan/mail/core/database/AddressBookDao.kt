package dev.kosslan.mail.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
internal abstract class AddressBookDao {
    @Query(
        """
        SELECT * FROM address_books
        ORDER BY sortOrder ASC, name COLLATE NOCASE ASC, accountId ASC, id ASC
        """,
    )
    abstract fun observeAll(): Flow<List<AddressBookEntity>>

    @Query("DELETE FROM address_books WHERE accountId = :accountId")
    protected abstract suspend fun deleteForAccount(accountId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun insertAll(addressBooks: List<AddressBookEntity>)

    @Transaction
    open suspend fun replace(accountId: String, addressBooks: List<AddressBookEntity>) {
        deleteForAccount(accountId)
        insertAll(addressBooks)
    }
}
