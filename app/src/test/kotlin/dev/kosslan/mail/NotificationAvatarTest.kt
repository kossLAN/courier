package dev.kosslan.mail

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class NotificationAvatarTest {
    @Test
    fun `email initials match the RN row avatar rules`() {
        assertEquals("AP", notificationInitials("Alice Person", "alice@example.com"))
        assertEquals("AL", notificationInitials("Alice", "alice@example.com"))
        assertEquals("A", notificationInitials("", "alice@example.com"))
        assertEquals("?", notificationInitials("", ""))
    }

    @Test
    fun `favicon domain uses the registrable sender domain`() {
        assertEquals(
            "example.co.uk",
            notificationFaviconDomain("sender@news.example.co.uk"),
        )
        assertEquals("company.com", notificationFaviconDomain("sender@news.company.com"))
    }

    @Test
    fun `favicon domain skips personal providers`() {
        assertNull(notificationFaviconDomain("person@gmail.com"))
        assertNull(notificationFaviconDomain("person@example.com"))
    }
}
