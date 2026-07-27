package dev.kosslan.mail.core.model

/**
 * Rights granted to the current account for one mailbox.
 *
 * All values default to false so missing server fields never grant an action.
 */
public data class MailboxRights(
    public val mayReadItems: Boolean = false,
    public val mayAddItems: Boolean = false,
    public val mayRemoveItems: Boolean = false,
    public val maySetSeen: Boolean = false,
    public val maySetKeywords: Boolean = false,
    public val mayCreateChild: Boolean = false,
    public val mayRename: Boolean = false,
    public val mayDelete: Boolean = false,
    public val maySubmit: Boolean = false,
)

/** Mailbox state exposed by the data layer to mail feature screens. */
public data class Mailbox(
    public val id: String,
    public val name: String,
    public val parentId: String?,
    public val role: String?,
    public val sortOrder: Int,
    public val totalEmails: Int,
    public val unreadEmails: Int,
    public val totalThreads: Int,
    public val unreadThreads: Int,
    public val myRights: MailboxRights,
    public val isSubscribed: Boolean,
)

/**
 * Immutable node in the display-ready mailbox hierarchy.
 *
 * @property mailbox mailbox represented by this node
 * @property children sorted direct descendants
 * @property depth zero-based indentation depth
 */
public data class MailboxNode(
    public val mailbox: Mailbox,
    public val children: List<MailboxNode>,
    public val depth: Int,
)

/**
 * Builds the mailbox drawer hierarchy used by the RN behavioral reference.
 *
 * Root folders that only duplicate an existing role mailbox are removed unless
 * they own children, then every level is sorted by role, server sort order, and
 * name.
 */
public fun buildMailboxTree(mailboxes: List<Mailbox>): List<MailboxNode> {
    val nodes = deduplicateMailboxes(mailboxes).associate { mailbox ->
        mailbox.id to MutableMailboxNode(mailbox)
    }
    val roots = mutableListOf<MutableMailboxNode>()
    nodes.values.forEach { node ->
        val parent = node.mailbox.parentId?.let(nodes::get)
        if (parent == null) {
            roots += node
        } else {
            parent.children += node
        }
    }
    sortMailboxNodes(roots)
    return roots.map { it.freeze(depth = 0) }
}

/** Flattens [nodes] in traversal order while honoring the set of expanded ids. */
public fun flattenVisibleMailboxes(
    nodes: List<MailboxNode>,
    expanded: Set<String>,
): List<MailboxNode> = buildList {
    fun append(visibleNodes: List<MailboxNode>) {
        visibleNodes.forEach { node ->
            add(node)
            if (node.children.isNotEmpty() && node.mailbox.id in expanded) {
                append(node.children)
            }
        }
    }
    append(nodes)
}

/** Finds the trash mailbox by role, then by the localized-name fallbacks from RN. */
public fun findTrashMailbox(mailboxes: List<Mailbox>): Mailbox? = findSpecialMailbox(
    mailboxes = mailboxes,
    roles = setOf("trash"),
    names =
        setOf(
            "trash",
            "bin",
            "deleted",
            "deleted items",
            "corbeille",
            "messages supprimés",
            "éléments supprimés",
            "supprimé",
            "supprimés",
        ),
)

/** Finds the archive mailbox by role, then by common name fallbacks. */
public fun findArchiveMailbox(mailboxes: List<Mailbox>): Mailbox? = findSpecialMailbox(
    mailboxes = mailboxes,
    roles = setOf("archive"),
    names = setOf("archive", "archives", "archived"),
)

/** Finds the junk mailbox by role, then by common localized name fallbacks. */
public fun findJunkMailbox(mailboxes: List<Mailbox>): Mailbox? = findSpecialMailbox(
    mailboxes = mailboxes,
    roles = setOf("junk", "spam"),
    names =
        setOf(
            "junk",
            "spam",
            "indésirables",
            "indésirable",
            "courrier indésirable",
        ),
)

private fun deduplicateMailboxes(mailboxes: List<Mailbox>): List<Mailbox> {
    val roleMailboxes = mailboxes.filter { it.role != null }
    val referencedParents = mailboxes.mapNotNullTo(mutableSetOf(), Mailbox::parentId)
    return mailboxes.filter { mailbox ->
        mailbox.role != null ||
            mailbox.parentId != null ||
            mailbox.id in referencedParents ||
            roleMailboxes.none { roleMailbox ->
                val folderName = mailbox.name.lowercase()
                val roleName = roleMailbox.name.lowercase()
                folderName.contains(roleName) || roleName.contains(folderName)
            }
    }
}

private fun sortMailboxNodes(nodes: MutableList<MutableMailboxNode>) {
    nodes.sortWith(
        compareBy<MutableMailboxNode>(
            { ROLE_PRIORITY[it.mailbox.role] ?: ROLE_FALLBACK_PRIORITY },
            { it.mailbox.sortOrder },
            { it.mailbox.name.lowercase() },
        ),
    )
    nodes.forEach { sortMailboxNodes(it.children) }
}

private fun findSpecialMailbox(
    mailboxes: List<Mailbox>,
    roles: Set<String>,
    names: Set<String>,
): Mailbox? = mailboxes.firstOrNull { it.role in roles }
    ?: mailboxes.firstOrNull { mailbox ->
        val normalized = mailbox.name.lowercase()
        normalized in names || names.any(normalized::contains)
    }

private data class MutableMailboxNode(
    val mailbox: Mailbox,
    val children: MutableList<MutableMailboxNode> = mutableListOf(),
) {
    fun freeze(depth: Int): MailboxNode = MailboxNode(
        mailbox = mailbox,
        children = children.map { it.freeze(depth + 1) },
        depth = depth,
    )
}

private val ROLE_PRIORITY =
    mapOf(
        "inbox" to 0,
        "drafts" to 1,
        "sent" to 2,
        "archive" to 3,
        "junk" to 4,
        "spam" to 4,
        "trash" to 5,
    )
private const val ROLE_FALLBACK_PRIORITY: Int = 999
