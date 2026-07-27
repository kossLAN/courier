package dev.kosslan.mail.core.data.sync

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.database.StoredMailbox
import dev.kosslan.mail.core.jmap.MailboxDeltaResult
import dev.kosslan.mail.core.jmap.MailboxDto
import dev.kosslan.mail.core.jmap.MailboxGetResult
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test

class MailboxDeltaSyncerTest {
    @Test
    fun `mailbox changes merge changed objects and remove destroyed ids`() = runTest {
        val store =
            FakeMailboxSyncStore(
                mailboxes = listOf(storedMailbox("inbox", "Inbox"), storedMailbox("old", "Old")),
                state = "mailbox-1",
            )
        val remote =
            FakeMailboxSyncRemote(
                delta =
                    MailboxDeltaResult(
                        changed =
                            listOf(
                                mailbox("inbox", "Primary"),
                                mailbox("archive", "Archive"),
                            ),
                        destroyed = listOf("old"),
                        newState = "mailbox-2",
                    ),
            )

        val result = MailboxDeltaSyncer(store, remote).sync()

        assertEquals(AppResult.Success(MailboxSyncResult(fullRebuild = false)), result)
        assertEquals(listOf("inbox", "archive"), store.mailboxes.map(StoredMailbox::id))
        assertEquals("Primary", store.mailboxes.first().name)
        assertEquals("mailbox-2", store.state)
        assertFalse(remote.fullFetched)
    }

    @Test
    fun `missing or expired mailbox state falls back to full get`() = runTest {
        val full = MailboxGetResult(listOf(mailbox("inbox", "Inbox")), "mailbox-2")
        val missingStateStore = FakeMailboxSyncStore()
        val expiredStore =
            FakeMailboxSyncStore(listOf(storedMailbox("old", "Old")), "mailbox-1")
        val remote = FakeMailboxSyncRemote(delta = null, full = full)

        val missing = MailboxDeltaSyncer(missingStateStore, remote).sync()
        remote.fullFetched = false
        val expired = MailboxDeltaSyncer(expiredStore, remote).sync()

        assertEquals(AppResult.Success(MailboxSyncResult(fullRebuild = true)), missing)
        assertEquals(AppResult.Success(MailboxSyncResult(fullRebuild = true)), expired)
        assertEquals(listOf("inbox"), expiredStore.mailboxes.map(StoredMailbox::id))
        assertEquals("mailbox-2", expiredStore.state)
    }
}

private class FakeMailboxSyncStore(
    var mailboxes: List<StoredMailbox> = emptyList(),
    var state: String? = null,
) : MailboxSyncStore {
    override suspend fun mailboxes(): List<StoredMailbox> = mailboxes

    override suspend fun state(): String? = state

    override suspend fun replace(mailboxes: List<StoredMailbox>, state: String) {
        this.mailboxes = mailboxes
        this.state = state
    }
}

private class FakeMailboxSyncRemote(
    private val delta: MailboxDeltaResult?,
    private val full: MailboxGetResult = MailboxGetResult(emptyList(), "full"),
) : MailboxSyncRemote {
    var fullFetched: Boolean = false

    override suspend fun deltas(sinceState: String): MailboxDeltaResult? = delta

    override suspend fun getAll(): MailboxGetResult {
        fullFetched = true
        return full
    }
}

private fun mailbox(id: String, name: String): MailboxDto = MailboxDto(id = id, name = name)

private fun storedMailbox(id: String, name: String): StoredMailbox = StoredMailbox(
    id = id,
    name = name,
    parentId = null,
    role = null,
    sortOrder = 0,
    totalEmails = 0,
    unreadEmails = 0,
    totalThreads = 0,
    unreadThreads = 0,
    mayReadItems = true,
    mayAddItems = false,
    mayRemoveItems = false,
    maySetSeen = false,
    maySetKeywords = false,
    mayCreateChild = false,
    mayRename = false,
    mayDelete = false,
    maySubmit = false,
    isSubscribed = true,
)
