package dev.kosslan.mail.core.jmap.stalwart

import dev.kosslan.mail.core.jmap.FileNodeGetArgs
import kotlinx.serialization.json.JsonNull

/**
 * Builds the only reliable FileNode listing request for Stalwart.
 *
 * Stalwart v0.16.7 omits folder nodes from `FileNode/query`, and omits
 * `shareWith`/`myRights` unless explicitly requested. This mirrors
 * `bulwark-native/src/api/files.ts`: fetch all nodes with `FileNode/get`
 * and build the parent tree on the client.
 */
internal object FileNodeListStrategy {
    fun arguments(accountId: String): FileNodeGetArgs =
        FileNodeGetArgs(accountId = accountId, ids = JsonNull, properties = PROPERTIES)

    private val PROPERTIES =
        listOf(
            "id",
            "parentId",
            "name",
            "type",
            "blobId",
            "size",
            "created",
            "updated",
            "shareWith",
            "myRights",
        )
}
