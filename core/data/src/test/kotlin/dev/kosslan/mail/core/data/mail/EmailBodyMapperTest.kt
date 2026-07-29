package dev.kosslan.mail.core.data.mail

import dev.kosslan.mail.core.jmap.EmailDto
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class EmailBodyMapperTest {
    // RFC 8621 hands back message ids with the angle brackets stripped, but
    // In-Reply-To and References have to carry them back to the server.
    @Test
    fun `parsed message ids regain their angle brackets`() {
        val body = email(messageId = listOf("m1@example.com")).toStoredBody(NOW).toDomain(ACCOUNT)

        assertEquals("<m1@example.com>", body.messageId)
    }

    @Test
    fun `a references chain joins into one header value`() {
        val body =
            email(references = listOf("m0@example.com", "m1@example.com"))
                .toStoredBody(NOW)
                .toDomain(ACCOUNT)

        assertEquals("<m0@example.com> <m1@example.com>", body.references)
    }

    // A server that never stripped the brackets must not end up with doubled
    // ones in the outgoing header.
    @Test
    fun `already bracketed ids are left alone`() {
        val body = email(messageId = listOf("<m1@example.com>")).toStoredBody(NOW).toDomain(ACCOUNT)

        assertEquals("<m1@example.com>", body.messageId)
    }

    @Test
    fun `absent and empty message ids stay null`() {
        val absent = email().toStoredBody(NOW).toDomain(ACCOUNT)
        val empty = email(messageId = emptyList(), references = listOf(" ")).toStoredBody(NOW)

        assertNull(absent.messageId)
        assertNull(absent.references)
        assertNull(empty.toDomain(ACCOUNT).messageId)
        assertNull(empty.toDomain(ACCOUNT).references)
    }

    private fun email(
        messageId: List<String>? = null,
        references: List<String>? = null,
    ): EmailDto = EmailDto(
        id = "e1",
        threadId = "t1",
        mailboxIds = mapOf("mb-1" to true),
        keywords = emptyMap(),
        size = 10,
        receivedAt = "2026-05-30T12:00:00Z",
        messageId = messageId,
        references = references,
    )

    private companion object {
        const val NOW: Long = 1_785_000_000_000
        const val ACCOUNT: String = "person@example.com@mail.example.com"
    }
}
