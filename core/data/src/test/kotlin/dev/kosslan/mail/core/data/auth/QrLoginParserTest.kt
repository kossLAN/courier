package dev.kosslan.mail.core.data.auth

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class QrLoginParserTest {
    @Test
    fun `parses a custom connect payload`() {
        assertEquals(
            QrLoginPayload.Connect("https://mail.example.com"),
            QrLoginParser.parse(
                "bulwarkmail://connect?server=https%3A%2F%2Fmail.example.com",
            ),
        )
    }

    @Test
    fun `parses a custom one-time pairing payload`() {
        assertEquals(
            QrLoginPayload.Pair("https://mail.example.com", "one-time-code"),
            QrLoginParser.parse(
                "bulwarkmail://pair" +
                    "?server=https%3A%2F%2Fmail.example.com&code=one-time-code",
            ),
        )
    }

    @Test
    fun `treats a bare https URL as a connect payload`() {
        assertEquals(
            QrLoginPayload.Connect("https://mail.example.com/login"),
            QrLoginParser.parse("  https://mail.example.com/login  "),
        )
    }

    @Test
    fun `rejects non-http servers and pairing payloads without a code`() {
        assertNull(QrLoginParser.parse("bulwarkmail://connect?server=ftp%3A%2F%2Fexample.com"))
        assertNull(QrLoginParser.parse("bulwarkmail://pair?server=https%3A%2F%2Fexample.com"))
        assertNull(QrLoginParser.parse("not a QR login payload"))
    }
}
