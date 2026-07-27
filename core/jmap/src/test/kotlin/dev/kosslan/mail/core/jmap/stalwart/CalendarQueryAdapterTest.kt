package dev.kosslan.mail.core.jmap.stalwart

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class CalendarQueryAdapterTest {
    @Test
    fun `calendarQuery_usesSingularInCalendar`() {
        val filter = CalendarQueryAdapter.filter(listOf("cal-1"))

        assertEquals(
            jsonObject("""{"inCalendar":"cal-1"}"""),
            filter,
        )
    }

    @Test
    fun `calendarQuery_ORsMultipleSingularConditions`() {
        val filter = CalendarQueryAdapter.filter(listOf("cal-1", "cal-2"))

        assertEquals(resourceJson("stalwart/calendar-query-multiple.json"), filter)
    }

    @Test
    fun `calendarQuery_omitsFilterForEveryCalendar`() {
        assertNull(CalendarQueryAdapter.filter(emptyList()))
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
