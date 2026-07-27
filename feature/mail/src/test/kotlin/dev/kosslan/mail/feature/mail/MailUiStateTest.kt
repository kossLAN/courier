package dev.kosslan.mail.feature.mail

import org.junit.Assert.assertEquals
import org.junit.Test

class MailUiStateTest {
    @Test
    fun `inbox filters compose with sender subject and preview search`() {
        val state = previewInboxState()

        assertEquals(
            listOf("e1"),
            state.copy(inboxFilter = InboxFilter.UNREAD).visibleEmails().map { it.id },
        )
        assertEquals(
            listOf("e1"),
            state.copy(inboxFilter = InboxFilter.STARRED).visibleEmails().map { it.id },
        )
        assertEquals(
            listOf("e1"),
            state.copy(searchQuery = "Alice").visibleEmails().map { it.id },
        )
        assertEquals(
            listOf("e2"),
            state.copy(searchQuery = "delivery errors").visibleEmails().map { it.id },
        )
        assertEquals(
            emptyList<String>(),
            state
                .copy(
                    searchQuery = "server",
                    inboxFilter = InboxFilter.ATTACHMENTS,
                ).visibleEmails()
                .map { it.id },
        )
    }
}
