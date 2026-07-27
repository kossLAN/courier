package dev.kosslan.mail.core.jmap

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class BlobClientTest {
    private lateinit var server: MockWebServer
    private lateinit var jmapClient: JmapClient
    private lateinit var blobClient: BlobClient

    @BeforeEach
    fun setUp() {
        server = MockWebServer()
        server.start()
        jmapClient = JmapClient(OkHttpClient())
        blobClient = BlobClient(jmapClient)
    }

    @AfterEach
    fun tearDown() {
        server.close()
    }

    @Test
    fun `should construct download URL from template`() = runTest {
        connect()

        val url =
            blobClient.downloadUrl(
                blobId = "blob-123",
                name = "document.pdf",
                type = "application/pdf",
            )

        assertEquals(
            server.url(
                "/download/acc-1/blob-123/document.pdf?type=application%2Fpdf",
            ).toString(),
            url,
        )
    }

    @Test
    fun `should use default name and type when not provided`() = runTest {
        connect()

        val url = blobClient.downloadUrl("blob-456")

        assertTrue(url.contains("blob-456"))
        assertTrue(url.contains("download"))
        assertTrue(url.contains("application%2Foctet-stream"))
    }

    @Test
    fun `should encode special characters in name`() = runTest {
        connect()

        val url =
            blobClient.downloadUrl(
                blobId = "blob-789",
                name = "my file (1).pdf",
                type = "application/pdf",
            )

        assertTrue(url.contains("my%20file%20(1).pdf"))
    }

    @Test
    fun `downloads authenticated blob bytes from the session template`() = runTest {
        connect()
        server.enqueue(MockResponse(body = "attachment-body"))

        val bytes =
            blobClient.download(
                blobId = "blob-download",
                name = "notes.txt",
                type = "text/plain",
            )

        assertEquals("attachment-body", bytes.decodeToString())
        val request = server.takeRequest()
        assertEquals(
            "/download/acc-1/blob-download/notes.txt?type=text%2Fplain",
            request.url.encodedPath + "?" + request.url.encodedQuery,
        )
        assertTrue(request.headers["Authorization"]?.startsWith("Basic ") == true)
    }

    @Test
    fun `parses flat Stalwart upload response and sends explicit content length`() = runTest {
        connect()
        server.enqueueJson(
            """{"blobId":"blob-flat","type":"text/plain","size":5}""",
        )

        val result = blobClient.upload("hello".toByteArray(), "text/plain")

        assertEquals("blob-flat", result.blobId)
        assertEquals(5L, result.size)
        val request = server.takeRequest()
        assertEquals("5", request.headers["Content-Length"])
        assertNull(request.headers["Transfer-Encoding"])
    }

    @Test
    fun `parses per-account nested Stalwart upload response`() = runTest {
        connect()
        server.enqueueJson(
            """{"acc-1":{"blobId":"blob-nested","type":"image/png","size":4}}""",
        )

        val result = blobClient.upload(byteArrayOf(1, 2, 3, 4), "image/png")

        assertEquals("blob-nested", result.blobId)
        assertEquals(4L, result.size)
    }

    private suspend fun connect() {
        server.enqueueJson(server.sessionJson())
        jmapClient.connect(
            server.url("/").toString(),
            Credentials.Basic("user", "pass"),
        )
        server.takeRequest()
    }
}
