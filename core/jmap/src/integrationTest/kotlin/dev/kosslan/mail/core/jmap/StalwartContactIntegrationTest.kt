package dev.kosslan.mail.core.jmap

import dev.kosslan.mail.lib.vcard.contactToVCard
import dev.kosslan.mail.lib.vcard.parseVCard
import java.util.UUID
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StalwartContactIntegrationTest {
    @Test
    fun `vCard round trip preserves a real Stalwart contact card`() = runTest {
        val client = connectedClient()
        assertTrue(client.hasCapability(JmapCapabilities.CONTACTS))
        val api = ContactApi(client)
        val existingBooks = api.getAddressBooks()
        val createdBook =
            existingBooks.firstOrNull()
                ?: api.createAddressBook("vCard integration ${UUID.randomUUID()}")
        val deleteBookAfterTest = existingBooks.isEmpty()
        var contactId: String? = null

        try {
            val sourceName = "Ada Integration"
            val sourceEmail = "ada-${UUID.randomUUID()}@android-mail.test"
            val imported =
                parseVCard(
                    """
                    BEGIN:VCARD
                    VERSION:3.0
                    FN:$sourceName
                    N:Integration;Ada;;;
                    EMAIL;TYPE=WORK:$sourceEmail
                    TEL;TYPE=CELL:+1-555-0142
                    END:VCARD
                    """.trimIndent(),
                ).single()
            val created = api.createContact(imported, createdBook.id)
            contactId = created.requiredContactString("id")

            val stored = api.getContacts(listOf(contactId)).single()
            val exported = contactToVCard(stored)
            val reparsed = parseVCard(exported).single()

            assertEquals(sourceName, reparsed.contactFullName())
            assertEquals(sourceEmail, reparsed.contactEmail())
            assertTrue("BEGIN:VCARD" in exported)
            assertTrue("END:VCARD" in exported)
        } finally {
            contactId?.let { api.deleteContacts(listOf(it)) }
            if (deleteBookAfterTest) api.deleteAddressBook(createdBook.id)
        }
    }

    private suspend fun connectedClient(): JmapClient = JmapClient(OkHttpClient()).also { client ->
        client.connect(
            serverUrl = environment("STALWART_URL", CONTACT_SERVER_URL),
            credentials =
                Credentials.Basic(
                    username = environment("STALWART_TEST_USER", CONTACT_TEST_USER),
                    password =
                        environment("STALWART_TEST_PASSWORD", CONTACT_TEST_PASSWORD),
                ),
        )
    }

    private fun environment(name: String, default: String): String =
        System.getenv(name)?.takeIf(String::isNotBlank) ?: default
}

private fun JsonObject.requiredContactString(name: String): String =
    requireNotNull(this[name]?.jsonPrimitive?.content) { "Missing $name in $this" }

private fun JsonObject.contactFullName(): String {
    val name = getValue("name").jsonObject
    return name["full"]?.jsonPrimitive?.content
        ?: name
            .getValue("components")
            .jsonArray
            .joinToString(" ") { component ->
                component.jsonObject.getValue("value").jsonPrimitive.content
            }
}

private fun JsonObject.contactEmail(): String =
    getValue("emails").jsonObject.values.single().jsonObject
        .getValue("address")
        .jsonPrimitive
        .content

private const val CONTACT_SERVER_URL = "http://127.0.0.1:18080"
private const val CONTACT_TEST_USER = "organizer@android-mail.test"
private const val CONTACT_TEST_PASSWORD = "integration-password"
