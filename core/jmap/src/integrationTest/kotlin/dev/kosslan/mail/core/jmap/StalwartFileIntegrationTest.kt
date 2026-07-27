package dev.kosslan.mail.core.jmap

import java.util.UUID
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StalwartFileIntegrationTest {
    @Test
    fun `folder upload download and share round trip against Stalwart`() = runTest {
        val client = connectedClient()
        assertTrue(client.hasCapability(JmapCapabilities.FILES))
        val api = FileApi(client)
        val suffix = UUID.randomUUID().toString()
        val source = "Stalwart FileNode integration $suffix".encodeToByteArray()
        var folder: FileNodeDto? = null

        try {
            folder = api.createFolder("integration-$suffix", null)
            val file =
                api.uploadFileNode(
                    bytes = source,
                    name = "payload.txt",
                    type = "text/plain",
                    parentId = folder.id,
                )

            val nodes = api.getAllFileNodes()
            val storedFolder = nodes.single { it.id == folder.id }
            val storedFile = nodes.single { it.id == file.id }
            assertNull(storedFolder.blobId)
            assertEquals(folder.id, storedFile.parentId)
            assertArrayEquals(source, api.downloadFileNode(storedFile))

            val target =
                api
                    .getPrincipals()
                    .first { it.id != api.primaryAccountId && it.type == "individual" }
            api.setFileNodeShare(
                fileNodeId = folder.id,
                principalId = target.id,
                rights = FileNodeRightsDto(mayRead = true),
            )
            val shared = api.getAllFileNodes().single { it.id == folder.id }
            assertTrue(shared.shareWith?.get(target.id)?.mayRead == true)

            api.setFileNodeShare(folder.id, target.id, null)
            val revoked = api.getAllFileNodes().single { it.id == folder.id }
            assertFalse(target.id in revoked.shareWith.orEmpty())
        } finally {
            folder?.let { api.deleteFileNodes(listOf(it.id)) }
        }
    }

    private suspend fun connectedClient(): JmapClient = JmapClient(OkHttpClient()).also { client ->
        client.connect(
            serverUrl = environment("STALWART_URL", FILE_SERVER_URL),
            credentials =
                Credentials.Basic(
                    username = environment("STALWART_TEST_USER", FILE_TEST_USER),
                    password = environment("STALWART_TEST_PASSWORD", FILE_TEST_PASSWORD),
                ),
        )
    }

    private fun environment(name: String, default: String): String =
        System.getenv(name)?.takeIf(String::isNotBlank) ?: default
}

private const val FILE_SERVER_URL = "http://127.0.0.1:18080"
private const val FILE_TEST_USER = "organizer@android-mail.test"
private const val FILE_TEST_PASSWORD = "integration-password"
