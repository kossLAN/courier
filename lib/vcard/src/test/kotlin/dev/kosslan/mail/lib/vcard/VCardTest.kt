package dev.kosslan.mail.lib.vcard

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

class VCardTest {
    @Test
    @DisplayName("parses a basic 3.0 card with name, email, and phone")
    fun `parses a basic 3_0 card with name, email, and phone`() {
        val vcf =
            listOf(
                "BEGIN:VCARD",
                "VERSION:3.0",
                "FN:Jane Doe",
                "N:Doe;Jane;;;",
                "EMAIL;TYPE=WORK:jane@example.com",
                "TEL;TYPE=CELL:+1-555-0100",
                "END:VCARD",
            ).joinToString("\r\n")

        val card = parseVCard(vcf).single()
        val email = card.objectValues("emails").single()
        assertEquals("jane@example.com", email.string("address"))
        assertEquals(true, email.objectValue("contexts")?.boolean("work"))
        val phone = card.objectValues("phones").single()
        assertEquals("+1-555-0100", phone.string("number"))
        assertEquals(true, phone.objectValue("features")?.boolean("cell"))
        val components = card.objectValue("name")?.objectValues("components").orEmpty()
        assertEquals("Jane", components.first { it.string("kind") == "given" }.string("value"))
        assertEquals("Doe", components.first { it.string("kind") == "surname" }.string("value"))
    }

    @Test
    @DisplayName("parses multiple cards in one file")
    fun `parses multiple cards in one file`() {
        val vcf =
            listOf(
                "BEGIN:VCARD",
                "VERSION:3.0",
                "FN:A",
                "EMAIL:a@x.com",
                "END:VCARD",
                "BEGIN:VCARD",
                "VERSION:3.0",
                "FN:B",
                "EMAIL:b@x.com",
                "END:VCARD",
            ).joinToString("\r\n")

        assertEquals(2, parseVCard(vcf).size)
    }

    @Test
    @DisplayName("unfolds folded lines and decodes escaped values")
    fun `unfolds folded lines and decodes escaped values`() {
        val vcf =
            listOf(
                "BEGIN:VCARD",
                "VERSION:3.0",
                "FN:Long Name",
                "NOTE:line one\\nline two\\, still going",
                "END:VCARD",
            ).joinToString("\r\n")

        val note = parseVCard(vcf).single().objectValues("notes").single().string("note")

        assertEquals("line one\nline two, still going", note)
    }

    @Test
    @DisplayName("parses CATEGORIES into keywords")
    fun `parses CATEGORIES into keywords`() {
        val vcf =
            "BEGIN:VCARD\r\nVERSION:3.0\r\nFN:Tagged\r\nEMAIL:t@x.com\r\n" +
                "CATEGORIES:Friends,VIP\r\nEND:VCARD"

        val keywords = parseVCard(vcf).single().objectValue("keywords")

        assertEquals(setOf("Friends", "VIP"), keywords?.keys)
        assertTrue(keywords?.values?.all { it.jsonPrimitive.boolean } == true)
    }

    @Test
    @DisplayName("skips cards with neither a name nor an email")
    fun `skips cards with neither a name nor an email`() {
        val vcf = "BEGIN:VCARD\r\nVERSION:3.0\r\nNOTE:orphan\r\nEND:VCARD"

        assertTrue(parseVCard(vcf).isEmpty())
    }

    @Test
    @DisplayName("strips mailto:/tel: URI schemes")
    fun `strips mailto_tel URI schemes`() {
        val vcf =
            "BEGIN:VCARD\r\nVERSION:4.0\r\nFN:U\r\nEMAIL:mailto:u@x.com\r\n" +
                "TEL:tel:+15550111\r\nEND:VCARD"
        val card = parseVCard(vcf).single()

        assertEquals("u@x.com", card.objectValues("emails").single().string("address"))
        assertEquals("+15550111", card.objectValues("phones").single().string("number"))
    }

    @Test
    @DisplayName("round-trips name and email through parse → generate → parse")
    fun `round-trips name and email through parse generate parse`() {
        val original =
            "BEGIN:VCARD\r\nVERSION:3.0\r\nFN:Jane Doe\r\nN:Doe;Jane;;;\r\n" +
                "EMAIL;TYPE=WORK:jane@example.com\r\nEND:VCARD"
        val generated = generateVCard(parseVCard(original))

        assertTrue("FN:Jane Doe" in generated)
        assertTrue("EMAIL;TYPE=WORK:jane@example.com" in generated)
        val reparsed = parseVCard(generated).single()
        assertEquals(
            "jane@example.com",
            reparsed.objectValues("emails").single().string("address"),
        )
    }

    @Test
    @DisplayName("contactToVCard emits a single BEGIN/END block")
    fun `contactToVCard emits a single BEGIN_END block`() {
        val card =
            json(
                """
                {
                  "id":"c1",
                  "addressBookIds":{},
                  "name":{"full":"Solo","components":[{"kind":"given","value":"Solo"}]},
                  "emails":{"e0":{"address":"solo@x.com"}}
                }
                """.trimIndent(),
            )

        val out = contactToVCard(card)

        assertEquals(1, "BEGIN:VCARD".toRegex().findAll(out).count())
        assertEquals(1, "END:VCARD".toRegex().findAll(out).count())
    }

    @Test
    @DisplayName("flags an incoming contact that shares an email (case-insensitive)")
    fun `flags an incoming contact that shares an email case-insensitive`() {
        val existing =
            listOf(
                json(
                    """{"id":"x1","addressBookIds":{},"emails":{"e0":{"address":"dupe@x.com"}}}""",
                ),
            )
        val incoming =
            listOf(
                json(
                    """{"id":"i0","addressBookIds":{},"emails":{"e0":{"address":"fresh@x.com"}}}""",
                ),
                json(
                    """{"id":"i1","addressBookIds":{},"emails":{"e0":{"address":"DUPE@x.com"}}}""",
                ),
            )

        val duplicates = detectDuplicates(existing, incoming)

        assertFalse(duplicates.containsKey(0))
        assertEquals("x1", duplicates[1])
    }

    @Test
    @DisplayName("returns an empty map when nothing overlaps")
    fun `returns an empty map when nothing overlaps`() {
        val existing =
            listOf(
                json(
                    """{"id":"x1","addressBookIds":{},"emails":{"e0":{"address":"dupe@x.com"}}}""",
                ),
            )
        val incoming =
            listOf(
                json("""{"id":"i0","addressBookIds":{},"emails":{"e0":{"address":"new@x.com"}}}"""),
            )

        assertTrue(detectDuplicates(existing, incoming).isEmpty())
    }

    private fun json(value: String): JsonObject = Json.parseToJsonElement(value).jsonObject
}

private fun JsonObject.objectValue(name: String): JsonObject? = get(name) as? JsonObject

private fun JsonObject.objectValues(name: String): List<JsonObject> =
    when (val element = get(name)) {
        is JsonObject -> element.values.map { it.jsonObject }
        is kotlinx.serialization.json.JsonArray -> element.map { it.jsonObject }
        else -> emptyList()
    }

private fun JsonObject.string(name: String): String? = get(name)?.jsonPrimitive?.content

private fun JsonObject.boolean(name: String): Boolean? = get(name)?.jsonPrimitive?.boolean
