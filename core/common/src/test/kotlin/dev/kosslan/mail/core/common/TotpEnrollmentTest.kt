package dev.kosslan.mail.core.common

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TotpEnrollmentTest {
    @Test
    fun `RFC 4648 base32 uses no padding`() {
        assertEquals("MZXW6", encodeTotpSecret("foo".encodeToByteArray()))
    }

    @Test
    fun `enrollment matches the React Native URL and formatting behavior`() {
        val enrollment =
            createTotpEnrollment(
                accountLabel = "ada+mail@example.com",
                secretBytes = ByteArray(20) { it.toByte() },
            )

        assertEquals("AAAQEAYEAUDAOCAJBIFQYDIOB4IBCEQT", enrollment.secret)
        assertEquals(
            "AAAQ EAYE AUDA OCAJ BIFQ YDIO B4IB CEQT",
            enrollment.formattedSecret,
        )
        assertTrue(
            enrollment.url.startsWith(
                "otpauth://totp/Stalwart:ada%2Bmail%40example.com?",
            ),
        )
        assertTrue(enrollment.url.contains("secret=${enrollment.secret}"))
        assertTrue(enrollment.url.contains("issuer=Stalwart"))
        assertTrue(enrollment.url.contains("algorithm=SHA1"))
        assertTrue(enrollment.url.contains("digits=6"))
        assertTrue(enrollment.url.contains("period=30"))
    }
}
