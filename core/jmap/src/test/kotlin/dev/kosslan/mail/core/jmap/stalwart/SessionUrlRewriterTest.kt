package dev.kosslan.mail.core.jmap.stalwart

import dev.kosslan.mail.core.jmap.JmapAccount
import dev.kosslan.mail.core.jmap.JmapCapabilities
import dev.kosslan.mail.core.jmap.JmapSession
import kotlinx.serialization.json.buildJsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SessionUrlRewriterTest {
    @Test
    fun `rewrites container internal origins and preserves RFC 6570 templates`() {
        val session =
            JmapSession(
                apiUrl = "http://stalwart:8080/jmap/",
                downloadUrl =
                    "http://stalwart:8080/download/" +
                        "{accountId}/{blobId}/{name}?type={type}",
                uploadUrl = "http://stalwart:8080/upload/{accountId}/",
                eventSourceUrl =
                    "http://stalwart:8080/eventsource/" +
                        "?types={types}&closeafter={closeafter}&ping={ping}",
                primaryAccounts = mapOf(JmapCapabilities.MAIL to "acc-1"),
                accounts =
                    mapOf(
                        "acc-1" to
                            JmapAccount(
                                name = "user@example.com",
                                isPersonal = true,
                                isReadOnly = false,
                            ),
                    ),
                capabilities = mapOf(JmapCapabilities.CORE to buildJsonObject {}),
                state = "state-1",
            )

        val rewritten = SessionUrlRewriter.rewrite(session, "https://mail.example.com:8443")

        assertEquals("https://mail.example.com:8443/jmap/", rewritten.apiUrl)
        assertEquals(
            "https://mail.example.com:8443/download/{accountId}/{blobId}/{name}?type={type}",
            rewritten.downloadUrl,
        )
        assertEquals(
            "https://mail.example.com:8443/eventsource/" +
                "?types={types}&closeafter={closeafter}&ping={ping}",
            rewritten.eventSourceUrl,
        )
    }

    @Test
    fun `leaves relative or already matching origins unchanged`() {
        val session =
            JmapSession(
                apiUrl = "https://mail.example.com/jmap/",
                downloadUrl = "/download/{blobId}",
                uploadUrl = "https://mail.example.com/upload/{accountId}/",
                eventSourceUrl = "https://mail.example.com/events",
                primaryAccounts = emptyMap(),
                accounts = emptyMap(),
                capabilities = emptyMap(),
                state = "state",
            )

        assertEquals(session, SessionUrlRewriter.rewrite(session, "https://mail.example.com"))
    }
}
