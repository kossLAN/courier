package dev.kosslan.mail.core.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class FileTreeTest {
    @Test
    fun `builds folders before files and keeps orphans visible`() {
        val folder = node("folder", "Docs", blobId = null)
        val child = node("child", "inside.txt", parent = folder.key)
        val rootFile = node("root", "alpha.txt")
        val orphan = node("orphan", "lost.txt", parent = FileNodeKey("acc-1", "missing"))

        val tree = buildFileTree(listOf(rootFile, child, orphan, folder))

        assertEquals(listOf("Docs", "alpha.txt", "lost.txt"), tree.map { it.node.name })
        assertEquals(listOf("inside.txt"), tree.first().children.map { it.node.name })
    }

    @Test
    fun `does not recurse forever through a parent cycle`() {
        val first = node("a", "A", parent = FileNodeKey("acc-1", "b"), blobId = null)
        val second = node("b", "B", parent = FileNodeKey("acc-1", "a"), blobId = null)

        assertEquals(emptyList<FileTreeNode>(), buildFileTree(listOf(first, second)))
    }

    private fun node(
        id: String,
        name: String,
        parent: FileNodeKey? = null,
        blobId: String? = "blob-$id",
    ): FileNode = FileNode(
        key = FileNodeKey("acc-1", id),
        name = name,
        parent = parent,
        blobId = blobId,
    )
}
