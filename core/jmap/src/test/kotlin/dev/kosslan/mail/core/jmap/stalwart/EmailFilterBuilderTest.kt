package dev.kosslan.mail.core.jmap.stalwart

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class EmailFilterBuilderTest {
    @Test
    fun `emailQuery filterOperator is wrapped in explicit AND`() {
        val fixture =
            checkNotNull(javaClass.getResource("/stalwart/email-filter-operator.json"))
                .readText()
                .let(Json::parseToJsonElement)
                .jsonObject

        val result =
            EmailFilterBuilder.build(
                mailboxId = fixture.getValue("mailboxId").jsonPrimitive.content,
                userFilter = fixture.getValue("userFilter").jsonObject,
            )

        assertEquals(fixture.getValue("expected").jsonObject, result)
    }
}
