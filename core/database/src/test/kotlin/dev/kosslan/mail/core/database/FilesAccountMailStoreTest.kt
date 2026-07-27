package dev.kosslan.mail.core.database

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FilesAccountMailStoreTest {
    private val database =
        MailDatabase.inMemory(ApplicationProvider.getApplicationContext<Context>())
    private val store: AccountMailStore = RoomAccountMailStore(database)

    @After
    fun tearDown() {
        store.close()
    }

    @Test
    fun `file snapshot keeps owning accounts and folder parent links`() = runTest {
        store.replaceFileNodes(
            listOf(
                node("acc-1", "folder", null, "Docs"),
                node("acc-1", "child", "folder", "inside.txt", "blob-child"),
                node("acc-shared", "shared", null, "Team", isShared = true),
            ),
        )

        val nodes = store.observeFileNodes().first()

        assertEquals(3, nodes.size)
        assertEquals("folder", nodes.single { it.id == "child" }.parentId)
        assertEquals("acc-shared", nodes.single { it.id == "shared" }.accountId)
    }

    @Test
    fun `quota replacement is isolated by JMAP account`() = runTest {
        store.replaceFileQuotas("acc-1", listOf(quota("acc-1", "own", 10)))
        store.replaceFileQuotas("acc-shared", listOf(quota("acc-shared", "shared", 20)))

        store.replaceFileQuotas("acc-1", listOf(quota("acc-1", "new", 30)))

        assertEquals(
            listOf("acc-1:new:30", "acc-shared:shared:20"),
            store.observeFileQuotas().first().map { "${it.accountId}:${it.id}:${it.used}" },
        )
    }

    private fun node(
        accountId: String,
        id: String,
        parentId: String?,
        name: String,
        blobId: String? = null,
        isShared: Boolean = false,
    ): StoredFileNode = StoredFileNode(
        accountId = accountId,
        id = id,
        parentId = parentId,
        name = name,
        type = "application/octet-stream",
        blobId = blobId,
        size = null,
        created = null,
        updated = null,
        myRightsJson = "{}",
        shareWithJson = "{}",
        isShared = isShared,
        accountName = accountId,
    )

    private fun quota(accountId: String, id: String, used: Long): StoredFileQuota = StoredFileQuota(
        accountId = accountId,
        id = id,
        resourceType = "octets",
        used = used,
        hardLimit = 100,
        scope = "account",
        name = null,
        description = null,
    )
}
