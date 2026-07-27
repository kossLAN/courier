package dev.kosslan.mail.core.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class MailboxTreeTest {
    @Test
    fun `builds role-prioritized nested tree and recalculates depths`() {
        val tree =
            buildMailboxTree(
                listOf(
                    mailbox("projects", "Projects", sortOrder = 9),
                    mailbox("child", "Android", parentId = "projects"),
                    mailbox("trash", "Trash", role = "trash"),
                    mailbox("inbox", "Inbox", role = "inbox"),
                    mailbox("sent", "Sent", role = "sent"),
                ),
            )

        assertEquals(listOf("inbox", "sent", "trash", "projects"), tree.map { it.mailbox.id })
        assertEquals("child", tree.last().children.single().mailbox.id)
        assertEquals(0, tree.last().depth)
        assertEquals(1, tree.last().children.single().depth)
    }

    @Test
    fun `drops an unreferenced root folder that duplicates a role mailbox`() {
        val tree =
            buildMailboxTree(
                listOf(
                    mailbox("sent", "Sent", role = "sent"),
                    mailbox("legacy", "Sent Mail"),
                ),
            )

        assertEquals(listOf("sent"), tree.map { it.mailbox.id })
    }

    @Test
    fun `keeps a duplicate-named root when it owns children`() {
        val tree =
            buildMailboxTree(
                listOf(
                    mailbox("sent", "Sent", role = "sent"),
                    mailbox("legacy", "Sent Mail"),
                    mailbox("child", "2026", parentId = "legacy"),
                ),
            )

        assertEquals(listOf("sent", "legacy"), tree.map { it.mailbox.id })
        assertEquals("child", tree.last().children.single().mailbox.id)
    }

    @Test
    fun `flattens only children of expanded nodes`() {
        val tree =
            buildMailboxTree(
                listOf(
                    mailbox("projects", "Projects"),
                    mailbox("child", "Android", parentId = "projects"),
                ),
            )

        assertEquals(
            listOf("projects"),
            flattenVisibleMailboxes(tree, emptySet()).map {
                it.mailbox.id
            },
        )
        assertEquals(
            listOf("projects", "child"),
            flattenVisibleMailboxes(tree, setOf("projects")).map { it.mailbox.id },
        )
    }

    @Test
    fun `finds special mailboxes by role before localized name fallbacks`() {
        val roleTrash = mailbox("role-trash", "Wastebasket", role = "trash")
        val nameTrash = mailbox("name-trash", "Deleted Items")
        val archive = mailbox("archive", "Archives")
        val junk = mailbox("junk", "Courrier indésirable")
        val mailboxes = listOf(nameTrash, roleTrash, archive, junk)

        assertEquals(roleTrash, findTrashMailbox(mailboxes))
        assertEquals(archive, findArchiveMailbox(mailboxes))
        assertEquals(junk, findJunkMailbox(mailboxes))
        assertNull(findTrashMailbox(emptyList()))
    }

    private fun mailbox(
        id: String,
        name: String,
        parentId: String? = null,
        role: String? = null,
        sortOrder: Int = 0,
    ): Mailbox = Mailbox(
        id = id,
        name = name,
        parentId = parentId,
        role = role,
        sortOrder = sortOrder,
        totalEmails = 0,
        unreadEmails = 0,
        totalThreads = 0,
        unreadThreads = 0,
        myRights = MailboxRights(),
        isSubscribed = true,
    )
}
