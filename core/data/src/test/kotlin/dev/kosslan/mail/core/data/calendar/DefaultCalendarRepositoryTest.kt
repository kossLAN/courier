package dev.kosslan.mail.core.data.calendar

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.database.StoredCalendar
import dev.kosslan.mail.core.database.StoredCalendarEvent
import dev.kosslan.mail.core.jmap.CalendarDto
import dev.kosslan.mail.core.jmap.CalendarEventGetResult
import dev.kosslan.mail.core.jmap.CalendarEventQueryResult
import dev.kosslan.mail.core.jmap.CalendarGetResult
import dev.kosslan.mail.core.jmap.NetworkException
import dev.kosslan.mail.core.model.CalendarAttendeeDraft
import dev.kosslan.mail.core.model.CalendarEventDraft
import dev.kosslan.mail.core.model.CalendarItemType
import dev.kosslan.mail.core.model.CalendarKey
import dev.kosslan.mail.core.model.CalendarParticipationStatus
import dev.kosslan.mail.core.model.CalendarRange
import dev.kosslan.mail.core.model.CalendarRecurrenceFrequency
import dev.kosslan.mail.core.model.RecurrenceEditScope
import dev.kosslan.mail.lib.jscalendar.BIRTHDAY_CALENDAR_ID
import dev.kosslan.mail.lib.jscalendar.BirthdayAnniversary
import dev.kosslan.mail.lib.jscalendar.BirthdayContact
import dev.kosslan.mail.lib.jscalendar.BirthdayDate
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DefaultCalendarRepositoryTest {
    @Test
    fun `birthday contacts appear through a read only virtual calendar`() = runTest {
        val birthdays =
            MutableStateFlow(
                listOf(
                    BirthdayContact(
                        id = "contact-1",
                        displayName = "Ada Lovelace",
                        anniversaries =
                            mapOf(
                                "birth" to
                                    BirthdayAnniversary(
                                        kind = "birth",
                                        date = BirthdayDate.Full(LocalDate.parse("1815-12-10")),
                                    ),
                            ),
                    ),
                ),
            )
        val repository =
            DefaultCalendarRepository(
                storage = FakeCalendarStorage(),
                remote = FakeCalendarRemote(),
                deviceZone = ZoneId.of("America/New_York"),
                services =
                    CalendarRepositoryServices(
                        birthdayContactSource = BirthdayContactSource { birthdays },
                    ),
            )

        val calendar = repository.observeCalendars().first().single()
        val events =
            repository
                .observeEvents(
                    CalendarRange(
                        start = LocalDateTime.parse("2026-12-01T00:00:00"),
                        endExclusive = LocalDateTime.parse("2027-01-01T00:00:00"),
                    ),
                ).first()

        assertEquals(BIRTHDAY_CALENDAR_ID, calendar.key.id)
        assertFalse(calendar.mayWrite)
        assertEquals("🎂 Ada Lovelace (211)", events.single().title)
        assertTrue(events.single().isReadOnly)
    }

    @Test
    fun `refresh stores normalized raw masters and filters dates client-side`() = runTest {
        val storage = FakeCalendarStorage()
        val remote =
            FakeCalendarRemote(
                calendars =
                    mapOf(
                        "acc-1" to
                            listOf(CalendarDto(id = "cal-1", name = "Personal")),
                    ),
                events =
                    mapOf(
                        "acc-1" to
                            listOf(
                                event("outside", "2026-06-01T10:00:00"),
                                event("inside", "2026-07-23T10:00:00"),
                            ),
                    ),
            )
        val repository = repository(storage, remote)

        val result = repository.refresh()
        val visible = repository.observeEvents(julyRange()).first()

        assertEquals(AppResult.Success(Unit), result)
        assertEquals(listOf("outside", "inside"), storage.events.value.map { it.id })
        assertEquals(listOf("inside"), visible.map { it.serverId })
        assertFalse(remote.queryReceivedDateBounds)
    }

    @Test
    fun `recurring masters expand in memory and retain the mutable server id`() = runTest {
        val storage = FakeCalendarStorage()
        val remote =
            FakeCalendarRemote(
                calendars =
                    mapOf(
                        "acc-1" to
                            listOf(CalendarDto(id = "cal-1", name = "Personal")),
                    ),
                events =
                    mapOf(
                        "acc-1" to
                            listOf(
                                event(
                                    id = "series-1",
                                    start = "2026-07-01T09:00:00",
                                    extra =
                                        """
                                        "duration": "PT1H",
                                        "timeZone": "America/New_York",
                                        "recurrenceRules": [{
                                          "frequency": "weekly",
                                          "count": 5
                                        }]
                                        """.trimIndent(),
                                ),
                            ),
                    ),
            )
        val repository = repository(storage, remote)

        repository.refresh()
        val events = repository.observeEvents(julyRange()).first()

        assertEquals(
            listOf(
                "2026-07-01T09:00",
                "2026-07-08T09:00",
                "2026-07-15T09:00",
                "2026-07-22T09:00",
                "2026-07-29T09:00",
            ),
            events.map { it.localStart.toString() },
        )
        assertTrue(events.all { it.serverId == "series-1" })
        assertTrue(events.all { it.isOccurrence })
        assertEquals(CalendarRecurrenceFrequency.WEEKLY, events.first().recurrence?.frequency)
        assertEquals(5, events.first().recurrence?.count)
        assertEquals(1, storage.events.value.size)
    }

    @Test
    fun `advanced recurrence selectors survive cache mapping and expand in memory`() = runTest {
        val storage = FakeCalendarStorage()
        val remote =
            FakeCalendarRemote(
                calendars =
                    mapOf(
                        "acc-1" to listOf(CalendarDto(id = "cal-1", name = "Personal")),
                    ),
                events =
                    mapOf(
                        "acc-1" to
                            listOf(
                                event(
                                    id = "month-end",
                                    start = "2026-07-31T09:00:00",
                                    extra =
                                        """
                                        "duration": "PT1H",
                                        "recurrenceRules": [{
                                          "frequency": "monthly",
                                          "count": 3,
                                          "byMonthDay": [-1]
                                        }]
                                        """.trimIndent(),
                                ),
                            ),
                    ),
            )
        val repository = repository(storage, remote)

        repository.refresh()
        val events =
            repository
                .observeEvents(
                    CalendarRange(
                        start = LocalDateTime.parse("2026-07-01T00:00:00"),
                        endExclusive = LocalDateTime.parse("2026-11-01T00:00:00"),
                    ),
                ).first()

        assertEquals(
            listOf("2026-07-31T09:00", "2026-08-31T09:00", "2026-09-30T09:00"),
            events.map { it.localStart.toString() },
        )
        assertEquals(setOf(-1), events.first().recurrence?.monthDays)
    }

    @Test
    fun `same calendar and event ids in shared accounts do not collide`() = runTest {
        val storage = FakeCalendarStorage()
        val remote =
            FakeCalendarRemote(
                accountIds = listOf("acc-1", "acc-shared"),
                calendars =
                    mapOf(
                        "acc-1" to listOf(CalendarDto(id = "default", name = "Personal")),
                        "acc-shared" to listOf(CalendarDto(id = "default", name = "Team")),
                    ),
                events =
                    mapOf(
                        "acc-1" to listOf(event("event", "2026-07-23T10:00:00")),
                        "acc-shared" to listOf(event("event", "2026-07-23T11:00:00")),
                    ),
            )
        val repository = repository(storage, remote)

        repository.refresh()

        assertEquals(
            listOf("acc-1:default", "acc-shared:default"),
            repository
                .observeCalendars()
                .first()
                .filterNot { it.isBirthday }
                .map { it.key.toString() },
        )
        assertEquals(
            listOf("acc-1:event", "acc-shared:event"),
            repository.observeEvents(julyRange()).first().map { it.key.toString() },
        )
    }

    @Test
    fun `shared account refresh failure does not discard a successful primary refresh`() = runTest {
        val storage = FakeCalendarStorage()
        val remote =
            FakeCalendarRemote(
                accountIds = listOf("acc-1", "acc-shared"),
                calendars =
                    mapOf(
                        "acc-1" to listOf(CalendarDto(id = "personal", name = "Personal")),
                    ),
                events =
                    mapOf(
                        "acc-1" to listOf(event("own", "2026-07-23T10:00:00")),
                    ),
                failureAccountIds = setOf("acc-shared"),
            )
        val repository = repository(storage, remote)

        val result = repository.refresh()

        assertEquals(AppResult.Success(Unit), result)
        assertEquals(listOf("personal"), storage.calendars.value.map { it.id })
        assertEquals(listOf("own"), storage.events.value.map { it.id })
    }

    @Test
    fun `visible calendar selection uses account-qualified keys`() = runTest {
        val storage = FakeCalendarStorage()
        storage.calendars.value =
            listOf(
                StoredCalendar("acc-1", "default", "Personal"),
                StoredCalendar("acc-shared", "default", "Team"),
            )
        storage.events.value =
            listOf(
                storedEvent("acc-1", "own", "default", "2026-07-23T10:00:00"),
                storedEvent("acc-shared", "shared", "default", "2026-07-23T11:00:00"),
            )
        val repository = repository(storage, FakeCalendarRemote())

        val events =
            repository
                .observeEvents(
                    range = julyRange(),
                    visibleCalendars = setOf(CalendarKey("acc-shared", "default")),
                ).first()

        assertEquals(listOf("shared"), events.map { it.serverId })
    }

    @Test
    fun `creating a meeting requests scheduling messages and caches participants`() = runTest {
        val storage = FakeCalendarStorage()
        val remote = FakeCalendarRemote()
        val repository = repository(storage, remote)

        val result =
            repository.createEvent(
                CalendarEventDraft(
                    calendar = CalendarKey("acc-1", "cal-1"),
                    title = "Planning",
                    start = LocalDateTime.parse("2026-07-23T10:00:00"),
                    attendees = listOf(CalendarAttendeeDraft(email = "guest@example.com")),
                ),
            )

        assertTrue(result is AppResult.Success)
        assertEquals(true, remote.createdSchedulingMessages)
        assertEquals(2, remote.createdEvent?.getValue("participants")?.jsonObject?.size)
        assertEquals("created-1", storage.events.value.single().id)
    }

    @Test
    fun `creating a task writes task fields without scheduling messages`() = runTest {
        val storage = FakeCalendarStorage()
        val remote = FakeCalendarRemote()
        val repository = repository(storage, remote)

        val result =
            repository.createEvent(
                CalendarEventDraft(
                    calendar = CalendarKey("acc-1", "cal-1"),
                    title = "File report",
                    start = LocalDateTime.parse("2026-07-23T10:00:00"),
                    type = CalendarItemType.TASK,
                    progress = "needs-action",
                    percentComplete = 0,
                ),
            )

        assertTrue(result is AppResult.Success)
        assertEquals(false, remote.createdSchedulingMessages)
        assertEquals("Task", remote.createdEvent?.getValue("@type")?.toString()?.trim('"'))
        assertEquals(
            "needs-action",
            remote.createdEvent?.getValue("progress")?.toString()?.trim('"'),
        )
    }

    @Test
    fun `editing this occurrence patches the raw master and caches the override`() = runTest {
        val storage = FakeCalendarStorage()
        storage.events.value = listOf(recurringStoredEvent())
        val remote = FakeCalendarRemote()
        val repository = repository(storage, remote)
        val occurrence =
            repository
                .observeEvents(julyRange())
                .first()
                .first { it.localStart == LocalDateTime.parse("2026-07-15T09:00:00") }

        val result =
            repository.updateEvent(
                event = occurrence,
                draft = occurrence.toDraft(title = "Only this standup"),
                scope = RecurrenceEditScope.THIS,
            )

        assertEquals(AppResult.Success(Unit), result)
        assertEquals("series-1", remote.updatedId)
        assertEquals(
            "Only this standup",
            Json
                .parseToJsonElement(storage.events.value.single().payloadJson)
                .jsonObject
                .getValue("recurrenceOverrides")
                .jsonObject
                .getValue("2026-07-15T09:00:00")
                .jsonObject
                .getValue("title")
                .toString()
                .trim('"'),
        )
    }

    @Test
    fun `editing this occurrence moves only the rendered occurrence`() = runTest {
        val storage = FakeCalendarStorage()
        storage.events.value = listOf(recurringStoredEvent())
        val remote = FakeCalendarRemote()
        val repository = repository(storage, remote)
        val occurrence =
            repository
                .observeEvents(julyRange())
                .first()
                .first { it.localStart == LocalDateTime.parse("2026-07-15T09:00:00") }

        repository.updateEvent(
            event = occurrence,
            draft =
                occurrence
                    .toDraft(title = "Moved standup")
                    .copy(start = LocalDateTime.parse("2026-07-15T11:30:00")),
            scope = RecurrenceEditScope.THIS,
        )

        val events = repository.observeEvents(julyRange()).first()
        assertEquals(
            listOf(
                "2026-07-01T09:00",
                "2026-07-08T09:00",
                "2026-07-15T11:30",
                "2026-07-22T09:00",
                "2026-07-29T09:00",
            ),
            events.map { it.localStart.toString() },
        )
        assertEquals("Moved standup", events[2].title)
    }

    @Test
    fun `editing this and future performs one split and caches both masters`() = runTest {
        val storage = FakeCalendarStorage()
        storage.events.value = listOf(recurringStoredEvent())
        val remote = FakeCalendarRemote()
        val repository = repository(storage, remote)
        val occurrence =
            repository
                .observeEvents(julyRange())
                .first()
                .first { it.localStart == LocalDateTime.parse("2026-07-15T09:00:00") }

        val result =
            repository.updateEvent(
                event = occurrence,
                draft = occurrence.toDraft(title = "Future standup"),
                scope = RecurrenceEditScope.THIS_AND_FUTURE,
            )

        assertEquals(AppResult.Success(Unit), result)
        assertEquals("series-1", remote.splitId)
        assertEquals(
            setOf("series-1", "series-2"),
            storage.events.value.mapTo(mutableSetOf()) {
                it.id
            },
        )
        assertEquals(
            3,
            Json
                .parseToJsonElement(
                    storage.events.value.first { it.id == "series-2" }.payloadJson,
                ).jsonObject
                .getValue("recurrenceRules")
                .jsonArray
                .single()
                .jsonObject
                .getValue("count")
                .toString()
                .toInt(),
        )
    }

    @Test
    fun `deleting one occurrence updates the master instead of destroying a synthetic id`() =
        runTest {
            val storage = FakeCalendarStorage()
            storage.events.value = listOf(recurringStoredEvent())
            val remote = FakeCalendarRemote()
            val repository = repository(storage, remote)
            val occurrence =
                repository
                    .observeEvents(julyRange())
                    .first()
                    .first { it.localStart == LocalDateTime.parse("2026-07-15T09:00:00") }

            val result = repository.deleteEvent(occurrence, RecurrenceEditScope.THIS)

            assertEquals(AppResult.Success(Unit), result)
            assertEquals("series-1", remote.updatedId)
            assertEquals(null, remote.deletedId)
        }

    @Test
    fun `RSVP targets the mutable master and updates the cached participant`() = runTest {
        val storage = FakeCalendarStorage()
        storage.events.value =
            listOf(
                recurringStoredEvent(
                    extra =
                        """
                        ,"participants": {
                          "me": {
                            "name": "Me",
                            "calendarAddress": "mailto:me@example.com",
                            "participationStatus": "needs-action"
                          }
                        },
                        "organizerCalendarAddress": "organizer@example.com"
                        """.trimIndent(),
                ),
            )
        val remote = FakeCalendarRemote()
        val repository = repository(storage, remote)
        val occurrence = repository.observeEvents(julyRange()).first().first()

        val result =
            repository.rsvp(
                event = occurrence,
                participantId = "me",
                status = CalendarParticipationStatus.ACCEPTED,
            )

        assertEquals(AppResult.Success(Unit), result)
        assertEquals("series-1", remote.rsvpId)
        assertEquals("me", remote.rsvpParticipantId)
        assertTrue(occurrence.participants.single().isCurrentUser)
        assertEquals(
            "mailto:organizer@example.com",
            remote.rsvpReplyTo?.getValue("imip")?.toString()?.trim('"'),
        )
        assertEquals(
            "accepted",
            Json
                .parseToJsonElement(storage.events.value.single().payloadJson)
                .jsonObject
                .getValue("participants")
                .jsonObject
                .getValue("me")
                .jsonObject
                .getValue("participationStatus")
                .toString()
                .trim('"'),
        )
    }

    @Test
    fun `iCalendar import uploads parses batches and caches created events`() = runTest {
        val storage = FakeCalendarStorage()
        val remote = FakeCalendarRemote()
        val repository = repository(storage, remote)
        val bytes = "BEGIN:VCALENDAR\r\nEND:VCALENDAR".toByteArray()

        val result =
            repository.importIcs(
                bytes = bytes,
                calendar = CalendarKey("acc-1", "cal-1"),
            )

        assertEquals(AppResult.Success(2), result)
        assertTrue(bytes.contentEquals(remote.uploadedCalendar))
        assertEquals("cal-1", remote.importCalendarId)
        assertEquals(
            setOf("imported-1", "imported-2"),
            storage.events.value.mapTo(mutableSetOf()) {
                it.id
            },
        )
    }

    @Test
    fun `iCalendar import skips UIDs that already exist in another calendar`() = runTest {
        val storage = FakeCalendarStorage()
        val remote =
            FakeCalendarRemote(
                events =
                    mapOf(
                        "acc-1" to
                            listOf(
                                event("existing", "2026-07-20T09:00:00").withUid(
                                    "uid-parsed-1",
                                ),
                            ),
                    ),
            )
        val repository = repository(storage, remote)

        val result =
            repository.importIcs(
                bytes = "BEGIN:VCALENDAR\r\nEND:VCALENDAR".toByteArray(),
                calendar = CalendarKey("acc-1", "cal-1"),
            )

        assertEquals(AppResult.Success(1), result)
        assertEquals(listOf("parsed-2"), remote.importedSourceIds)
        assertEquals(listOf("imported-1"), storage.events.value.map { it.id })
    }
}

private fun JsonObject.withUid(uid: String): JsonObject =
    JsonObject(this + ("uid" to Json.parseToJsonElement(""""$uid"""")))

private fun storedEvent(
    accountId: String,
    id: String,
    calendarId: String,
    start: String,
): StoredCalendarEvent = StoredCalendarEvent(
    accountId = accountId,
    id = id,
    calendarIds = setOf(calendarId),
    title = id,
    start = start,
    payloadJson =
        """
            {
              "id": "$id",
              "uid": "uid-$id",
              "calendarIds": {"$calendarId": true},
              "title": "$id",
              "start": "$start",
              "duration": "PT1H"
            }
        """.trimIndent(),
)

private fun recurringStoredEvent(extra: String = ""): StoredCalendarEvent = StoredCalendarEvent(
    accountId = "acc-1",
    id = "series-1",
    calendarIds = setOf("cal-1"),
    title = "Standup",
    start = "2026-07-01T09:00:00",
    payloadJson =
        """
        {
          "id": "series-1",
          "uid": "uid-series-1",
          "calendarIds": {"cal-1": true},
          "title": "Standup",
          "start": "2026-07-01T09:00:00",
          "duration": "PT30M",
          "recurrenceRules": [{"frequency":"weekly","count":5}]
          $extra
        }
        """.trimIndent(),
)
