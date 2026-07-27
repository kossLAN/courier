package dev.kosslan.mail.core.data.calendar

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.database.StoredCalendarEvent
import dev.kosslan.mail.core.jmap.CalendarDto
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test

/** Location round-trips and refresh serialization for the calendar repository. */
class CalendarLocationRefreshTest {
    @Test
    fun `stored JSCalendar locations map to the primary location name`() {
        val stored = locatedStoredEvent(
            """
            {"loc-1": {"@type": "Location", "name": "Studio 4"}}
            """.trimIndent(),
        )

        val domain = stored.toLibEvent().toDomain(stored, TEST_LOCAL_ACCOUNT_ID, ZoneId.of("UTC"))

        assertEquals("Studio 4", domain.location)
    }

    @Test
    fun `location read prefers our own entry key over foreign map order`() {
        val stored = locatedStoredEvent(
            """
            {
              "unnamed": {"@type": "Location", "coordinates": "geo:48.8,2.3"},
              "foreign": {"@type": "Location", "name": "Lobby"},
              "location": {"@type": "Location", "name": "Studio 4"}
            }
            """.trimIndent(),
        )

        val domain = stored.toLibEvent().toDomain(stored, TEST_LOCAL_ACCOUNT_ID, ZoneId.of("UTC"))

        assertEquals("Studio 4", domain.location)
    }

    @Test
    fun `location read skips unnamed entries and falls back to the first named one`() {
        val stored = locatedStoredEvent(
            """
            {
              "unnamed": {"@type": "Location", "coordinates": "geo:48.8,2.3"},
              "foreign": {"@type": "Location", "name": "Lobby"}
            }
            """.trimIndent(),
        )

        val domain = stored.toLibEvent().toDomain(stored, TEST_LOCAL_ACCOUNT_ID, ZoneId.of("UTC"))

        assertEquals("Lobby", domain.location)
    }

    @Test
    fun `clearing the location drops the cached property instead of storing null`() = runTest {
        val storage = FakeCalendarStorage()
        storage.events.value =
            listOf(
                locatedStoredEvent(
                    """
                    {"location": {"@type": "Location", "name": "Studio 4"}}
                    """.trimIndent(),
                ),
            )
        val remote = FakeCalendarRemote()
        val repository = repository(storage, remote)
        val event = repository.observeEvents(julyRange()).first().single()

        val result =
            repository.updateEvent(
                event = event,
                draft = event.toDraft(title = "Located"),
            )

        assertEquals(AppResult.Success(Unit), result)
        val payload =
            Json.parseToJsonElement(storage.events.value.single().payloadJson).jsonObject
        assertFalse("locations" in payload)
    }

    @Test
    fun `concurrent refreshes serialize their read-then-replace passes`() = runTest {
        val storage = FakeCalendarStorage()
        val remote =
            FakeCalendarRemote(
                calendars =
                    mapOf(
                        "acc-1" to
                            listOf(CalendarDto(id = "cal-1", name = "Personal")),
                    ),
                events = mapOf("acc-1" to listOf(event("one", "2026-07-23T10:00:00"))),
            )
        val repository = repository(storage, remote)

        val first = launch { repository.refresh() }
        val second = launch { repository.refresh() }
        first.join()
        second.join()

        assertEquals(2, remote.completedRefreshPasses)
        assertEquals(1, remote.maxConcurrentRefreshPasses)
    }
}

private fun locatedStoredEvent(locationsJson: String): StoredCalendarEvent = StoredCalendarEvent(
    accountId = "acc-1",
    id = "located",
    calendarIds = setOf("cal-1"),
    title = "Located",
    start = "2026-07-23T10:00:00",
    payloadJson =
        """
        {
          "id": "located",
          "uid": "uid-located",
          "calendarIds": {"cal-1": true},
          "title": "Located",
          "start": "2026-07-23T10:00:00",
          "duration": "PT1H",
          "locations": $locationsJson
        }
        """.trimIndent(),
)
