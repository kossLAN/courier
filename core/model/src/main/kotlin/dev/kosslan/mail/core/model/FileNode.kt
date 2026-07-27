package dev.kosslan.mail.core.model

/** Stable identity of a FileNode inside its owning JMAP account. */
public data class FileNodeKey(public val accountId: String, public val id: String)

/** Rights granted to a principal or held by the current viewer. */
public data class FileNodeRights(
    public val mayRead: Boolean = false,
    public val mayAddChildren: Boolean = false,
    public val mayRename: Boolean = false,
    public val mayDelete: Boolean = false,
    public val mayModifyContent: Boolean = false,
    public val mayShare: Boolean = false,
)

/** UI-safe cached file or folder. */
public data class FileNode(
    public val key: FileNodeKey,
    public val name: String,
    public val parent: FileNodeKey? = null,
    public val type: String = "application/octet-stream",
    public val blobId: String? = null,
    public val size: Long? = null,
    public val created: String? = null,
    public val updated: String? = null,
    public val myRights: FileNodeRights? = null,
    public val shareWith: Map<String, FileNodeRights> = emptyMap(),
    public val isShared: Boolean = false,
    public val accountName: String? = null,
) {
    /** Whether this node is a real blob-less container. */
    public val isFolder: Boolean
        get() = blobId == null
}

/** RFC 9670 principal exposed to the share picker. */
public data class FilePrincipal(
    public val id: String,
    public val type: String,
    public val name: String,
    public val description: String? = null,
    public val email: String? = null,
)

/** Cached storage quota associated with a JMAP account. */
public data class FileQuota(
    public val accountId: String,
    public val id: String,
    public val resourceType: String,
    public val used: Long,
    public val hardLimit: Long? = null,
    public val scope: String? = null,
    public val name: String? = null,
    public val description: String? = null,
) {
    /** Fraction of the hard limit consumed, clamped for progress indicators. */
    public val usedFraction: Float?
        get() = hardLimit?.takeIf {
            it > 0
        }?.let { (used.toDouble() / it).coerceIn(0.0, 1.0).toFloat() }
}

/** One node and its recursively sorted children in the client-built hierarchy. */
public data class FileTreeNode(public val node: FileNode, public val children: List<FileTreeNode>)

/**
 * Builds the FileNode hierarchy client-side from parent links.
 *
 * Orphans are retained at the root so a stale or inaccessible parent never
 * makes an otherwise downloadable file disappear.
 */
public fun buildFileTree(nodes: List<FileNode>): List<FileTreeNode> {
    val nodeKeys = nodes.mapTo(mutableSetOf(), FileNode::key)
    val grouped =
        nodes.groupBy { node ->
            node.parent?.takeIf(nodeKeys::contains)
        }

    fun branch(parent: FileNodeKey?, ancestors: Set<FileNodeKey>): List<FileTreeNode> =
        grouped[parent]
            .orEmpty()
            .asSequence()
            .filterNot { it.key in ancestors }
            .sortedWith(
                compareByDescending<FileNode> { it.isFolder }
                    .thenBy(String.CASE_INSENSITIVE_ORDER, FileNode::name)
                    .thenBy { it.key.accountId }
                    .thenBy { it.key.id },
            ).map { node ->
                FileTreeNode(
                    node = node,
                    children = branch(node.key, ancestors + node.key),
                )
            }.toList()

    return branch(null, emptySet())
}
