package dev.kosslan.mail.core.data.avatar

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okio.Buffer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class SenderFaviconRepositoryTest {
    private lateinit var server: MockWebServer
    private lateinit var repository: SenderFaviconRepository

    @BeforeEach
    fun setUp() {
        server = MockWebServer()
        server.start()
        repository =
            DuckDuckGoSenderFaviconRepository(
                httpClient = OkHttpClient(),
                ioDispatcher = Dispatchers.IO,
                iconBaseUrl = server.url("/ip3/"),
            )
    }

    @AfterEach
    fun tearDown() {
        server.close()
    }

    @Test
    fun `favicon domain uses the registrable sender domain`() {
        assertEquals("example.co.uk", senderFaviconDomain("sender@news.example.co.uk"))
        assertEquals("company.com", senderFaviconDomain("sender@news.company.com"))
    }

    @Test
    fun `favicon domain skips personal providers`() {
        assertNull(senderFaviconDomain("person@gmail.com"))
        assertNull(senderFaviconDomain("person@example.com"))
        assertNull(senderFaviconDomain("not-an-email"))
    }

    @Test
    fun `loads and caches a favicon by sender domain`() = runTest {
        val icon = byteArrayOf(1, 2, 3, 4)
        server.enqueue(MockResponse.Builder().body(Buffer().write(icon)).build())

        val first = repository.load("updates@news.company.com")
        val second = repository.load("alerts@company.com")

        assertTrue(icon.contentEquals(first))
        assertTrue(icon.contentEquals(second))
        assertEquals("/ip3/company.com.ico", server.takeRequest().url.encodedPath)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `does not request personal-provider icons`() = runTest {
        assertNull(repository.load("person@gmail.com"))

        assertEquals(0, server.requestCount)
    }

    @Test
    fun `failed domains are not requested again during the session`() = runTest {
        server.enqueue(MockResponse(code = 404))

        assertNull(repository.load("first@company.com"))
        assertNull(repository.load("second@company.com"))

        assertEquals(1, server.requestCount)
    }

    @Test
    fun `rejects favicon bodies over one mebibyte`() = runTest {
        val oversized = ByteArray(1024 * 1024 + 1)
        server.enqueue(MockResponse.Builder().body(Buffer().write(oversized)).build())

        assertNull(repository.load("updates@company.com"))
    }
}
