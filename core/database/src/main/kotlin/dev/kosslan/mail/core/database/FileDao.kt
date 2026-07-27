package dev.kosslan.mail.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
internal abstract class FileDao {
    @Query(
        """
        SELECT * FROM file_nodes
        ORDER BY isShared ASC, accountName COLLATE NOCASE ASC,
                 name COLLATE NOCASE ASC, accountId ASC, id ASC
        """,
    )
    abstract fun observeNodes(): Flow<List<FileNodeEntity>>

    @Query("SELECT * FROM file_quotas ORDER BY accountId ASC, resourceType ASC, id ASC")
    abstract fun observeQuotas(): Flow<List<FileQuotaEntity>>

    @Query("DELETE FROM file_nodes")
    protected abstract suspend fun deleteAllNodes()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun insertNodes(nodes: List<FileNodeEntity>)

    @Transaction
    open suspend fun replaceAllNodes(nodes: List<FileNodeEntity>) {
        deleteAllNodes()
        insertNodes(nodes)
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertNode(node: FileNodeEntity)

    @Query("DELETE FROM file_nodes WHERE accountId = :accountId AND id IN (:ids)")
    abstract suspend fun deleteNodes(accountId: String, ids: Set<String>)

    @Query("DELETE FROM file_quotas WHERE accountId = :accountId")
    protected abstract suspend fun deleteQuotas(accountId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun insertQuotas(quotas: List<FileQuotaEntity>)

    @Transaction
    open suspend fun replaceQuotas(accountId: String, quotas: List<FileQuotaEntity>) {
        deleteQuotas(accountId)
        insertQuotas(quotas)
    }
}
