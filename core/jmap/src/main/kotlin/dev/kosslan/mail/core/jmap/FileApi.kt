package dev.kosslan.mail.core.jmap

import dev.kosslan.mail.core.jmap.stalwart.FileNodeListStrategy
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Typed FileNode, sharing, principal, quota, and blob operations. */
@Suppress("TooManyFunctions") // FileNode's protocol surface is one cohesive typed JMAP facade.
public class FileApi(
    private val client: JmapClient,
    private val blobs: BlobClient = BlobClient(client),
) {
    /** Primary account that owns newly created root FileNodes. */
    public val primaryAccountId: String
        get() = filesAccountId()

    /** Whether this session supports RFC 9670 principal sharing. */
    public val supportsSharing: Boolean
        get() = client.hasCapability(JmapCapabilities.PRINCIPALS)

    /**
     * Fetches every visible file and folder across the primary and shared accounts.
     *
     * Shared ids and parent ids are namespaced with their owning account id.
     */
    public suspend fun getAllFileNodesAcrossAccounts(): List<FileNodeDto> {
        val primaryAccountId = filesAccountId()
        val accounts = checkNotNull(client.currentSession).accounts
        return buildList {
            filesCapableAccountIds(primaryAccountId, accounts).forEach { accountId ->
                val nodes =
                    if (accountId == primaryAccountId) {
                        getAllFileNodes(accountId)
                    } else {
                        try {
                            getAllFileNodes(accountId)
                        } catch (_: JmapException) {
                            emptyList()
                        }
                    }
                val shared = accountId != primaryAccountId
                nodes.forEach { node ->
                    add(
                        node.copy(
                            id = node.id.namespaced(accountId, shared),
                            parentId = node.parentId?.namespaced(accountId, shared),
                            accountId = accountId,
                            accountName = accounts[accountId]?.name ?: accountId,
                            isShared = shared,
                        ),
                    )
                }
            }
        }
    }

    /** Fetches all nodes in [accountId] with the Stalwart-safe get strategy. */
    public suspend fun getAllFileNodes(accountId: String = filesAccountId()): List<FileNodeDto> =
        client
            .request {
                val get = call(FileNodeGetMethod, FileNodeListStrategy.arguments(accountId))
                if (supportsSharing) useCapability(JmapCapabilities.PRINCIPALS_OWNER)
                get
            }.list

    /** Creates a real blob-less folder under [parentId]. */
    public suspend fun createFolder(
        name: String,
        parentId: String?,
        accountId: String = filesAccountId(),
    ): FileNodeDto {
        val payload =
            buildJsonObject {
                put("name", JsonPrimitive(name))
                parentId?.let { put("parentId", JsonPrimitive(it.rawNodeId())) }
            }
        val response =
            client.request {
                call(
                    FileNodeSetMethod,
                    FileNodeSetArgs(
                        accountId = accountId,
                        create = mapOf(NEW_FOLDER_CREATION_ID to payload),
                    ),
                )
            }
        response.notCreated[NEW_FOLDER_CREATION_ID]?.raiseFileSetError()
        val created =
            response.created[NEW_FOLDER_CREATION_ID]
                ?: throw ProtocolException("FileNode/set omitted the created folder")
        return FileNodeDto(
            id = created.requireString("id"),
            name = name,
            parentId = parentId?.rawNodeId(),
            accountId = accountId,
            accountName = client.currentSession?.accounts?.get(accountId)?.name,
        )
    }

    /** Uploads bytes, then creates a blob-backed FileNode. */
    public suspend fun uploadFileNode(
        bytes: ByteArray,
        name: String,
        type: String,
        parentId: String?,
        accountId: String = filesAccountId(),
    ): FileNodeDto {
        val upload = blobs.upload(bytes, type, accountId)
        val storedType =
            upload.type
                .takeIf { it.length <= MAX_STORED_MEDIA_TYPE_LENGTH }
                ?: DEFAULT_FILE_TYPE
        val payload =
            buildJsonObject {
                put("name", JsonPrimitive(name))
                put("type", JsonPrimitive(storedType))
                put("blobId", JsonPrimitive(upload.blobId))
                put("size", JsonPrimitive(upload.size))
                parentId?.let { put("parentId", JsonPrimitive(it.rawNodeId())) }
            }
        val response =
            client.request {
                call(
                    FileNodeSetMethod,
                    FileNodeSetArgs(
                        accountId = accountId,
                        create = mapOf(NEW_FILE_CREATION_ID to payload),
                    ),
                )
            }
        response.notCreated[NEW_FILE_CREATION_ID]?.raiseFileSetError()
        val created =
            response.created[NEW_FILE_CREATION_ID]
                ?: throw ProtocolException("FileNode/set omitted the created file")
        return FileNodeDto(
            id = created.requireString("id"),
            name = name,
            parentId = parentId?.rawNodeId(),
            type = storedType,
            blobId = upload.blobId,
            size = upload.size,
            accountId = accountId,
            accountName = client.currentSession?.accounts?.get(accountId)?.name,
        )
    }

    /** Renames or moves [id] using the supplied non-null values. */
    public suspend fun updateFileNode(
        id: String,
        name: String? = null,
        parentId: String? = null,
        accountId: String = filesAccountId(),
    ) {
        val patch =
            buildJsonObject {
                name?.let { put("name", JsonPrimitive(it)) }
                parentId?.let { put("parentId", JsonPrimitive(it.rawNodeId())) }
            }
        val rawId = id.rawNodeId()
        val response =
            client.request {
                call(
                    FileNodeSetMethod,
                    FileNodeSetArgs(accountId = accountId, update = mapOf(rawId to patch)),
                )
            }
        response.notUpdated[rawId]?.raiseFileSetError()
    }

    /** Moves [id] under [parentId], with `null` explicitly moving it to the root. */
    public suspend fun moveFileNode(
        id: String,
        parentId: String?,
        accountId: String = filesAccountId(),
    ) {
        val rawId = id.rawNodeId()
        val patch =
            buildJsonObject {
                put(
                    "parentId",
                    parentId?.let { JsonPrimitive(it.rawNodeId()) } ?: JsonNull,
                )
            }
        val response =
            client.request {
                call(
                    FileNodeSetMethod,
                    FileNodeSetArgs(accountId = accountId, update = mapOf(rawId to patch)),
                )
            }
        response.notUpdated[rawId]?.raiseFileSetError()
    }

    /** Destroys [ids] and asks Stalwart to cascade through folder descendants. */
    public suspend fun deleteFileNodes(ids: List<String>, accountId: String = filesAccountId()) {
        if (ids.isEmpty()) return
        val rawIds = ids.map(String::rawNodeId)
        val response =
            client.request {
                call(
                    FileNodeSetMethod,
                    FileNodeSetArgs(
                        accountId = accountId,
                        destroy = rawIds,
                        onDestroyRemoveChildren = true,
                    ),
                )
            }
        rawIds.firstNotNullOfOrNull(response.notDestroyed::get)?.raiseFileSetError()
    }

    /** Adds, changes, or revokes one principal's rights on [fileNodeId]. */
    public suspend fun setFileNodeShare(
        fileNodeId: String,
        principalId: String,
        rights: FileNodeRightsDto?,
        accountId: String = filesAccountId(),
    ) {
        val rawId = fileNodeId.rawNodeId()
        val patch =
            buildJsonObject {
                put(
                    "shareWith/${principalId.toJsonPointerToken()}",
                    rights?.let {
                        JmapJson.default.encodeToJsonElement(FileNodeRightsDto.serializer(), it)
                    }
                        ?: JsonNull,
                )
            }
        val response =
            client.request {
                useCapability(JmapCapabilities.PRINCIPALS_OWNER)
                call(
                    FileNodeSetMethod,
                    FileNodeSetArgs(accountId = accountId, update = mapOf(rawId to patch)),
                )
            }
        response.notUpdated[rawId]?.raiseFileSetError()
        if (rawId !in response.updated) {
            throw ProtocolException("Server did not confirm the share update")
        }
    }

    /** Lists principals through a query/get back-reference, or empty if unsupported. */
    public suspend fun getPrincipals(): List<PrincipalDto> {
        if (!supportsSharing) return emptyList()
        val accountId = client.accountId
        val builder = JmapRequestBuilder()
        val query = builder.call(PrincipalQueryMethod, PrincipalQueryArgs(accountId))
        val get =
            builder.call(
                PrincipalGetMethod,
                PrincipalGetArgs(accountId = accountId, referencedIds = query.ref("/ids")),
            )
        return client.execute(builder.build())[get].list
    }

    /** Reads storage quota objects when the capability is advertised. */
    public suspend fun getQuotas(accountId: String = filesAccountId()): List<QuotaDto> {
        if (!client.hasCapability(JmapCapabilities.QUOTA)) return emptyList()
        return client.request {
            call(QuotaGetMethod, QuotaGetArgs(accountId, JsonNull))
        }.list
    }

    /** Expands a file's authenticated blob download URL against its owning account. */
    public fun getFileNodeDownloadUrl(node: FileNodeDto): String {
        val blobId = node.blobId ?: throw IllegalArgumentException("Folders cannot be downloaded")
        return blobs.downloadUrl(
            blobId = blobId,
            name = node.name,
            type = node.type,
            accountId = node.accountId ?: filesAccountId(),
        )
    }

    /** Downloads a file's bytes from its owning account. */
    public suspend fun downloadFileNode(node: FileNodeDto): ByteArray {
        val blobId = node.blobId ?: throw IllegalArgumentException("Folders cannot be downloaded")
        return blobs.download(
            blobId = blobId,
            name = node.name,
            type = node.type,
            accountId = node.accountId ?: filesAccountId(),
        )
    }

    private fun filesAccountId(): String {
        val session = checkNotNull(client.currentSession) { "Not connected" }
        return session.primaryAccounts[JmapCapabilities.FILES] ?: client.accountId
    }

    private fun filesCapableAccountIds(
        primaryAccountId: String,
        accounts: Map<String, JmapAccount>,
    ): List<String> = buildList {
        add(primaryAccountId)
        accounts.forEach { (id, account) ->
            if (
                id != primaryAccountId &&
                (JmapCapabilities.FILES in account.accountCapabilities || !account.isPersonal)
            ) {
                add(id)
            }
        }
    }
}

private fun JsonObject.raiseFileSetError(): Nothing {
    val type = this["type"]?.jsonPrimitive?.content ?: "serverFail"
    val description = this["description"]?.jsonPrimitive?.content
    throw MethodErrorException(type, description, this)
}

private fun JsonObject.requireString(name: String): String = this[name]?.jsonPrimitive?.content
    ?: throw ProtocolException("FileNode/set omitted created $name")

private fun String.namespaced(accountId: String, shared: Boolean): String =
    if (shared) "$accountId:$this" else this

private fun String.rawNodeId(): String = substringAfter(':', this)

private fun String.toJsonPointerToken(): String = replace("~", "~0").replace("/", "~1")

private const val NEW_FOLDER_CREATION_ID = "new-dir"
private const val NEW_FILE_CREATION_ID = "new-file"
private const val MAX_STORED_MEDIA_TYPE_LENGTH = 30
