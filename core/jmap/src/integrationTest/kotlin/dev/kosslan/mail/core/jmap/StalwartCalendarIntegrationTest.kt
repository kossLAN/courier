package dev.kosslan.mail.core.jmap

import java.util.UUID
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StalwartCalendarIntegrationTest {
    @Test
    fun `this and future split persists two mutable recurring masters`() = runTest {
        val client = connectedClient()
        assertTrue(client.hasCapability(JmapCapabilities.CALENDARS))
        val calendarAdmin = CalendarAdminApi(client)
        val calendar = calendarAdmin.createCalendar("Recurrence integration ${UUID.randomUUID()}")
        val api = CalendarApi(client) { DEVICE_TIME_ZONE }
        val createdIds = mutableListOf<String>()

        try {
            val original =
                api.createEvent(
                    event =
                        jsonObject(
                            """
                            {
                              "@type":"Event",
                              "uid":"${UUID.randomUUID()}",
                              "title":"Weekly integration series",
                              "start":"2030-01-01T09:00:00",
                              "duration":"PT1H",
                              "timeZone":"$DEVICE_TIME_ZONE",
                              "recurrenceRules":[{"frequency":"weekly","count":6}]
                            }
                            """.trimIndent(),
                        ),
                    calendarId = calendar.id,
                )
            val originalId = original.requiredString("id")
            createdIds += originalId

            val successor =
                api.splitRecurringEvent(
                    eventId = originalId,
                    oldSeriesChanges =
                        jsonObject(
                            """
                            {
                              "recurrenceRules":[{
                                "frequency":"weekly",
                                "count":6,
                                "until":"2030-01-15T08:59:59"
                              }]
                            }
                            """.trimIndent(),
                        ),
                    futureEvent =
                        jsonObject(
                            """
                            {
                              "@type":"Event",
                              "uid":"${UUID.randomUUID()}",
                              "title":"Weekly integration successor",
                              "start":"2030-01-15T09:00:00",
                              "duration":"PT1H",
                              "timeZone":"$DEVICE_TIME_ZONE",
                              "recurrenceRules":[{"frequency":"weekly","count":4}]
                            }
                            """.trimIndent(),
                        ),
                    calendarId = calendar.id,
                )
            val successorId = successor.requiredString("id")
            createdIds += successorId

            val masters = api.getEvents(listOf(originalId, successorId)).list.associateBy {
                it.requiredString("id")
            }
            assertEquals(
                "2030-01-15T08:59:59",
                masters
                    .getValue(originalId)
                    .singleRecurrenceRule()
                    .requiredString("until"),
            )
            assertEquals(
                "2030-01-15T09:00:00",
                masters.getValue(successorId).requiredString("start"),
            )
            assertEquals(
                "weekly",
                masters
                    .getValue(successorId)
                    .singleRecurrenceRule()
                    .requiredString("frequency"),
            )
            assertNotEquals(originalId, successorId)
        } finally {
            api.deleteEvents(createdIds)
            calendarAdmin.deleteCalendar(calendar.id)
        }
    }

    @Test
    fun `RSVP status survives a Stalwart set and get round trip`() = runTest {
        val client = connectedClient()
        assertTrue(client.hasCapability(JmapCapabilities.CALENDARS))
        val calendarAdmin = CalendarAdminApi(client)
        val calendar = calendarAdmin.createCalendar("RSVP integration ${UUID.randomUUID()}")
        val api = CalendarApi(client) { DEVICE_TIME_ZONE }
        var eventId: String? = null

        try {
            val event =
                api.createEvent(
                    event =
                        jsonObject(
                            """
                            {
                              "@type":"Event",
                              "uid":"${UUID.randomUUID()}",
                              "title":"RSVP integration meeting",
                              "start":"2030-02-01T14:00:00",
                              "duration":"PT30M",
                              "timeZone":"$DEVICE_TIME_ZONE",
                              "participants":{
                                "owner":{
                                  "@type":"Participant",
                                  "calendarAddress":"mailto:organizer@android-mail.test",
                                  "roles":{"owner":true},
                                  "participationStatus":"accepted"
                                },
                                "attendee":{
                                  "@type":"Participant",
                                  "calendarAddress":"mailto:attendee@android-mail.test",
                                  "roles":{"attendee":true},
                                  "participationStatus":"needs-action",
                                  "expectReply":true
                                }
                              },
                              "replyTo":{"imip":"mailto:organizer@android-mail.test"}
                            }
                            """.trimIndent(),
                        ),
                    calendarId = calendar.id,
                    sendSchedulingMessages = true,
                )
            eventId = event.requiredString("id")

            api.rsvpEvent(
                eventId = eventId,
                participantId = "attendee",
                status = ParticipationStatus.ACCEPTED,
            )

            val stored = api.getEvents(listOf(eventId)).list.single()
            assertEquals(
                "accepted",
                stored
                    .getValue("participants")
                    .jsonObject
                    .getValue("attendee")
                    .jsonObject
                    .requiredString("participationStatus"),
            )
        } finally {
            eventId?.let { api.deleteEvents(listOf(it), sendSchedulingMessages = true) }
            calendarAdmin.deleteCalendar(calendar.id)
        }
    }

    private suspend fun connectedClient(): JmapClient = JmapClient(OkHttpClient()).also { client ->
        client.connect(
            serverUrl = environment("STALWART_URL", DEFAULT_SERVER_URL),
            credentials =
                Credentials.Basic(
                    username = environment("STALWART_TEST_USER", DEFAULT_TEST_USER),
                    password =
                        environment("STALWART_TEST_PASSWORD", DEFAULT_TEST_PASSWORD),
                ),
        )
    }

    private fun environment(name: String, default: String): String =
        System.getenv(name)?.takeIf(String::isNotBlank) ?: default

    private fun jsonObject(value: String): JsonObject = Json.parseToJsonElement(value).jsonObject
}

private fun JsonObject.requiredString(name: String): String =
    requireNotNull(this[name]?.jsonPrimitive?.content) { "Missing $name in $this" }

private fun JsonObject.singleRecurrenceRule(): JsonObject =
    getValue("recurrenceRules").jsonArray.single().jsonObject

private const val DEFAULT_SERVER_URL = "http://127.0.0.1:18080"
private const val DEFAULT_TEST_USER = "organizer@android-mail.test"
private const val DEFAULT_TEST_PASSWORD = "integration-password"
private const val DEVICE_TIME_ZONE = "America/New_York"
