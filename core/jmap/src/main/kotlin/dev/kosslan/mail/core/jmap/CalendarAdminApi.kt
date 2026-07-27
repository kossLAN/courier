package dev.kosslan.mail.core.jmap

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Calendar collection administration for one connected [JmapClient]. */
public class CalendarAdminApi(private val client: JmapClient) {
    /** Creates a visible, subscribed calendar. */
    public suspend fun createCalendar(
        name: String,
        color: String? = null,
        accountId: String = client.accountId,
    ): CalendarDto {
        val calendar =
            buildJsonObject {
                put("name", JsonPrimitive(name))
                color?.let { put("color", JsonPrimitive(it)) }
                put("isVisible", JsonPrimitive(true))
                put("isSubscribed", JsonPrimitive(true))
            }
        val response =
            client.request {
                call(
                    CalendarSetMethod,
                    CalendarSetArgs(
                        accountId = accountId,
                        create = mapOf(NEW_CALENDAR_CREATION_ID to calendar),
                    ),
                )
            }
        response.notCreated[NEW_CALENDAR_CREATION_ID]?.raiseCalendarSetError()
        val created =
            response.created[NEW_CALENDAR_CREATION_ID]
                ?: throw ProtocolException("Calendar/set omitted the created calendar")
        val id =
            created["id"]?.jsonPrimitive?.content
                ?: throw ProtocolException("Calendar/set omitted the created calendar id")
        return CalendarDto(
            id = id,
            name = name,
            color = color,
            isVisible = true,
            isSubscribed = true,
        )
    }

    /**
     * Makes [calendarId] the default via Stalwart's writable request argument.
     *
     * `isDefault` itself is read-only and must never be patched.
     */
    public suspend fun setDefaultCalendar(
        calendarId: String,
        accountId: String = client.accountId,
    ) {
        client.request {
            call(
                CalendarSetMethod,
                CalendarSetArgs(
                    accountId = accountId,
                    onSuccessSetIsDefault = calendarId,
                ),
            )
        }
    }

    /**
     * Deletes [calendarId] and its events.
     *
     * Stalwart rejects deletion of a non-empty calendar unless
     * `onDestroyRemoveEvents` is set.
     */
    public suspend fun deleteCalendar(calendarId: String, accountId: String = client.accountId) {
        val response =
            client.request {
                call(
                    CalendarSetMethod,
                    CalendarSetArgs(
                        accountId = accountId,
                        destroy = listOf(calendarId),
                        onDestroyRemoveEvents = true,
                    ),
                )
            }
        response.notDestroyed[calendarId]?.raiseCalendarSetError()
    }
}

private const val NEW_CALENDAR_CREATION_ID = "new-calendar"
