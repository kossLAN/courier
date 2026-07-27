package dev.kosslan.mail.core.jmap

import dev.kosslan.mail.core.jmap.stalwart.FileNodeMediaTypeSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** Rights granted on a JMAP FileNode. */
@Serializable
public data class FileNodeRightsDto(
    public val mayRead: Boolean = false,
    public val mayAddChildren: Boolean = false,
    public val mayRename: Boolean = false,
    public val mayDelete: Boolean = false,
    public val mayModifyContent: Boolean = false,
    public val mayShare: Boolean = false,
)

/** Wire representation of one JMAP FileNode. */
@Serializable
public data class FileNodeDto(
    public val id: String,
    public val name: String,
    public val parentId: String? = null,
    @Serializable(with = FileNodeMediaTypeSerializer::class)
    public val type: String = DEFAULT_FILE_TYPE,
    public val blobId: String? = null,
    public val size: Long? = null,
    public val created: String? = null,
    public val updated: String? = null,
    public val myRights: FileNodeRightsDto? = null,
    public val shareWith: Map<String, FileNodeRightsDto>? = null,
    @Transient public val isShared: Boolean = false,
    @Transient public val accountId: String? = null,
    @Transient public val accountName: String? = null,
) {
    /**
     * Whether this node is a real server container.
     *
     * Stalwart treats every blob-backed node as a file even when its legacy
     * MIME marker is `d`; only a missing blob can own children.
     */
    public val isFolder: Boolean
        get() = blobId == null
}

/** RFC 9670 principal visible to the authenticated user. */
@Serializable
public data class PrincipalDto(
    public val id: String,
    public val type: String,
    public val name: String,
    public val description: String? = null,
    public val email: String? = null,
)

/** RFC 9425 storage quota object. */
@Serializable
public data class QuotaDto(
    public val id: String,
    public val resourceType: String,
    public val used: Long,
    public val hardLimit: Long? = null,
    public val scope: String? = null,
    public val name: String? = null,
    public val description: String? = null,
)

@Serializable
internal data class FileNodeGetArgs(
    val accountId: String,
    val ids: JsonElement,
    val properties: List<String>,
)

@Serializable
internal data class FileNodeGetResponse(
    val accountId: String = "",
    val state: String = "",
    val list: List<FileNodeDto> = emptyList(),
    val notFound: List<String> = emptyList(),
)

internal data object FileNodeGetMethod : JmapMethod<FileNodeGetArgs, FileNodeGetResponse> {
    override val name: String = "FileNode/get"
    override val capability: String = JmapCapabilities.FILES
    override val argumentsSerializer = FileNodeGetArgs.serializer()
    override val responseSerializer = FileNodeGetResponse.serializer()
}

@Serializable
internal data class FileNodeSetArgs(
    val accountId: String,
    val create: Map<String, JsonObject>? = null,
    val update: Map<String, JsonObject>? = null,
    val destroy: List<String>? = null,
    val onDestroyRemoveChildren: Boolean? = null,
)

@Serializable
internal data class FileNodeSetResponse(
    val accountId: String = "",
    val oldState: String = "",
    val newState: String = "",
    val created: Map<String, JsonObject> = emptyMap(),
    val updated: Map<String, JsonObject?> = emptyMap(),
    val destroyed: List<String> = emptyList(),
    val notCreated: Map<String, JsonObject> = emptyMap(),
    val notUpdated: Map<String, JsonObject> = emptyMap(),
    val notDestroyed: Map<String, JsonObject> = emptyMap(),
)

internal data object FileNodeSetMethod : JmapMethod<FileNodeSetArgs, FileNodeSetResponse> {
    override val name: String = "FileNode/set"
    override val capability: String = JmapCapabilities.FILES
    override val argumentsSerializer = FileNodeSetArgs.serializer()
    override val responseSerializer = FileNodeSetResponse.serializer()
}

@Serializable
internal data class PrincipalQueryArgs(val accountId: String)

@Serializable
internal data class PrincipalQueryResponse(
    val accountId: String = "",
    val queryState: String = "",
    val ids: List<String> = emptyList(),
)

internal data object PrincipalQueryMethod :
    JmapMethod<PrincipalQueryArgs, PrincipalQueryResponse> {
    override val name: String = "Principal/query"
    override val capability: String = JmapCapabilities.PRINCIPALS
    override val argumentsSerializer = PrincipalQueryArgs.serializer()
    override val responseSerializer = PrincipalQueryResponse.serializer()
}

@Serializable
internal data class PrincipalGetArgs(
    val accountId: String,
    @SerialName("#ids") val referencedIds: ResultReference,
)

@Serializable
internal data class PrincipalGetResponse(
    val accountId: String = "",
    val state: String = "",
    val list: List<PrincipalDto> = emptyList(),
)

internal data object PrincipalGetMethod : JmapMethod<PrincipalGetArgs, PrincipalGetResponse> {
    override val name: String = "Principal/get"
    override val capability: String = JmapCapabilities.PRINCIPALS
    override val argumentsSerializer = PrincipalGetArgs.serializer()
    override val responseSerializer = PrincipalGetResponse.serializer()
}

@Serializable
internal data class QuotaGetArgs(val accountId: String, val ids: JsonElement)

@Serializable
internal data class QuotaGetResponse(
    val accountId: String = "",
    val state: String = "",
    val list: List<QuotaDto> = emptyList(),
)

internal data object QuotaGetMethod : JmapMethod<QuotaGetArgs, QuotaGetResponse> {
    override val name: String = "Quota/get"
    override val capability: String = JmapCapabilities.QUOTA
    override val argumentsSerializer = QuotaGetArgs.serializer()
    override val responseSerializer = QuotaGetResponse.serializer()
}

internal const val DEFAULT_FILE_TYPE: String = "application/octet-stream"
