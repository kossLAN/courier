package dev.kosslan.mail.core.data.files

import dev.kosslan.mail.core.database.AccountMailStore
import dev.kosslan.mail.core.database.StoredFileNode
import dev.kosslan.mail.core.database.StoredFileQuota
import kotlinx.coroutines.flow.Flow

internal interface FileStorage {
    fun observeNodes(): Flow<List<StoredFileNode>>

    suspend fun replaceNodes(nodes: List<StoredFileNode>)

    suspend fun upsertNode(node: StoredFileNode)

    suspend fun deleteNodes(accountId: String, ids: Set<String>)

    fun observeQuotas(): Flow<List<StoredFileQuota>>

    suspend fun replaceQuotas(accountId: String, quotas: List<StoredFileQuota>)
}

internal class DatabaseFileStorage(private val store: AccountMailStore) : FileStorage {
    override fun observeNodes(): Flow<List<StoredFileNode>> = store.observeFileNodes()

    override suspend fun replaceNodes(nodes: List<StoredFileNode>) {
        store.replaceFileNodes(nodes)
    }

    override suspend fun upsertNode(node: StoredFileNode) {
        store.upsertFileNode(node)
    }

    override suspend fun deleteNodes(accountId: String, ids: Set<String>) {
        store.deleteFileNodes(accountId, ids)
    }

    override fun observeQuotas(): Flow<List<StoredFileQuota>> = store.observeFileQuotas()

    override suspend fun replaceQuotas(accountId: String, quotas: List<StoredFileQuota>) {
        store.replaceFileQuotas(accountId, quotas)
    }
}
