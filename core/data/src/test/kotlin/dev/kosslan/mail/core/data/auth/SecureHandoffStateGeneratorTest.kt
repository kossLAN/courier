package dev.kosslan.mail.core.data.auth

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SecureHandoffStateGeneratorTest {
    @Test
    fun `create returns unique URL-safe 256-bit states`() {
        val generator = SecureHandoffStateGenerator()

        val first = generator.create()
        val second = generator.create()

        assertEquals(43, first.length)
        assertTrue(first.all { it.isLetterOrDigit() || it == '-' || it == '_' })
        assertNotEquals(first, second)
    }
}
