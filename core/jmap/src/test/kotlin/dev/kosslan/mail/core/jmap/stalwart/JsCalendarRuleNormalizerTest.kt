package dev.kosslan.mail.core.jmap.stalwart

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

class JsCalendarRuleNormalizerTest {
    @Test
    fun `should normalize a singular recurrenceRule object to the plural array form`() {
        val normalized =
            JsCalendarRuleNormalizer.fromWire(
                resourceJson("stalwart/calendar-event-singular-recurrence.json"),
            )

        val recurrence = normalized.getValue("recurrenceRules").jsonArray.single().jsonObject
        assertEquals("weekly", recurrence.getValue("frequency").jsonPrimitive.content)
        assertEquals(5, recurrence.getValue("interval").jsonPrimitive.content.toInt())
        val excluded =
            normalized.getValue("excludedRecurrenceRules").jsonArray.single().jsonObject
        assertEquals(10, excluded.getValue("interval").jsonPrimitive.content.toInt())
        assertFalse("recurrenceRule" in normalized)
        assertFalse("excludedRecurrenceRule" in normalized)
    }

    @Test
    fun `should keep an array-valued recurrenceRule as-is (JMAP-created events)`() {
        val normalized =
            JsCalendarRuleNormalizer.fromWire(
                resourceJson("stalwart/calendar-event-array-recurrence.json"),
            )

        assertEquals(
            2,
            normalized
                .getValue("recurrenceRules")
                .jsonArray
                .single()
                .jsonObject
                .getValue("interval")
                .jsonPrimitive
                .content
                .toInt(),
        )
    }

    @Test
    fun `should leave an already-normalized event unchanged`() {
        val event =
            jsonObject(
                """{"id":"ev1","recurrenceRules":[{"frequency":"daily"}]}""",
            )

        assertSame(event, JsCalendarRuleNormalizer.fromWire(event))
    }

    @Test
    fun `should send recurrence as a singular cleaned object`() {
        val event =
            jsonObject(
                """
                {
                  "title": "Series",
                  "recurrenceRules": [
                    {"frequency": "weekly", "interval": 5, "until": null}
                  ]
                }
                """.trimIndent(),
            )

        val wire = JsCalendarRuleNormalizer.toWire(event)

        assertFalse("recurrenceRules" in wire)
        assertEquals(
            jsonObject("""{"frequency":"weekly","interval":5}"""),
            wire.getValue("recurrenceRule").jsonObject,
        )
    }

    @Test
    fun `empty recurrence list becomes explicit null`() {
        val wire =
            JsCalendarRuleNormalizer.toWire(
                jsonObject("""{"recurrenceRules":[]}"""),
            )

        assertSame(JsonNull, wire.getValue("recurrenceRule"))
    }

    private fun resourceJson(path: String): JsonObject {
        val value =
            checkNotNull(javaClass.classLoader.getResource(path)) {
                "Missing fixture: $path"
            }.readText()
        return jsonObject(value)
    }

    private fun jsonObject(value: String): JsonObject = Json.parseToJsonElement(value).jsonObject
}
