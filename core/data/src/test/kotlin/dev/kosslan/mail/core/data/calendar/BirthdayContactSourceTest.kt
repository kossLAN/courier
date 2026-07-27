package dev.kosslan.mail.core.data.calendar

import dev.kosslan.mail.core.database.StoredContactCard
import dev.kosslan.mail.lib.jscalendar.BirthdayDate
import java.time.Instant
import java.time.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class BirthdayContactSourceTest {
    @Test
    fun `cached JSContact anniversary shapes map to birthday generator input`() {
        val card =
            StoredContactCard(
                accountId = "acc-1",
                id = "contact-1",
                addressBookIds = setOf("book-1"),
                displayName = "Ada Lovelace",
                sortName = "Lovelace Ada",
                payloadJson =
                    """
                    {
                      "id":"contact-1",
                      "anniversaries":{
                        "partial":{"kind":"birth","date":"--12-10"},
                        "full":{"kind":"birth","date":"1815-12-10"},
                        "timestamp":{
                          "kind":"birth",
                          "date":{"@type":"Timestamp","utc":"1815-12-10T08:30:00Z"}
                        },
                        "other":{"kind":"wedding","date":"--07-23"}
                      }
                    }
                    """.trimIndent(),
            )

        val result = card.toBirthdayContact()

        assertEquals("Ada Lovelace", result?.displayName)
        assertEquals(
            BirthdayDate.Partial(month = 12, day = 10),
            result?.anniversaries?.get("partial")?.date,
        )
        assertEquals(
            BirthdayDate.Full(LocalDate.parse("1815-12-10")),
            result?.anniversaries?.get("full")?.date,
        )
        assertEquals(
            BirthdayDate.Timestamp(Instant.parse("1815-12-10T08:30:00Z")),
            result?.anniversaries?.get("timestamp")?.date,
        )
        assertEquals("wedding", result?.anniversaries?.get("other")?.kind)
    }
}
