package dev.kosslan.mail.core.jmap

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** Wire metadata for one JMAP calendar. */
@Serializable
public data class CalendarDto(
    public val id: String,
    public val name: String,
    public val description: String? = null,
    public val color: String? = null,
    public val isVisible: Boolean = true,
    public val isSubscribed: Boolean = true,
    public val isDefault: Boolean = false,
    public val sortOrder: Int = 0,
    public val myRights: JsonObject? = null,
)

@Serializable
internal data class CalendarGetArgs(val accountId: String, val ids: List<String>? = null)

@Serializable
internal data class CalendarGetResponse(
    val accountId: String = "",
    val state: String = "",
    val list: List<CalendarDto> = emptyList(),
    val notFound: List<String> = emptyList(),
)

internal data object CalendarGetMethod : JmapMethod<CalendarGetArgs, CalendarGetResponse> {
    override val name: String = "Calendar/get"
    override val capability: String = JmapCapabilities.CALENDARS
    override val argumentsSerializer = CalendarGetArgs.serializer()
    override val responseSerializer = CalendarGetResponse.serializer()
}

@Serializable
internal data class CalendarEventQueryArgs(
    val accountId: String,
    val filter: JsonObject? = null,
    val limit: Int = CALENDAR_EVENT_QUERY_LIMIT,
    val timeZone: String? = null,
)

@Serializable
internal data class CalendarEventQueryResponse(
    val accountId: String = "",
    val queryState: String = "",
    val canCalculateChanges: Boolean = false,
    val position: Int = 0,
    val ids: List<String> = emptyList(),
    val total: Int = 0,
    val limit: Int? = null,
)

internal data object CalendarEventQueryMethod :
    JmapMethod<CalendarEventQueryArgs, CalendarEventQueryResponse> {
    override val name: String = "CalendarEvent/query"
    override val capability: String = JmapCapabilities.CALENDARS
    override val argumentsSerializer = CalendarEventQueryArgs.serializer()
    override val responseSerializer = CalendarEventQueryResponse.serializer()
}

@Serializable
internal data class CalendarEventGetArgs(
    val accountId: String,
    val ids: List<String>,
    val properties: List<String>,
    val timeZone: String? = null,
)

@Serializable
internal data class CalendarEventGetResponse(
    val accountId: String = "",
    val state: String = "",
    val list: List<JsonObject> = emptyList(),
    val notFound: List<String> = emptyList(),
)

internal data object CalendarEventGetMethod :
    JmapMethod<CalendarEventGetArgs, CalendarEventGetResponse> {
    override val name: String = "CalendarEvent/get"
    override val capability: String = JmapCapabilities.CALENDARS
    override val argumentsSerializer = CalendarEventGetArgs.serializer()
    override val responseSerializer = CalendarEventGetResponse.serializer()
}

@Serializable
internal data class CalendarEventSetArgs(
    val accountId: String,
    val create: Map<String, JsonObject>? = null,
    val update: Map<String, JsonObject>? = null,
    val destroy: List<String>? = null,
    val sendSchedulingMessages: Boolean? = null,
)

@Serializable
internal data class CalendarEventSetResponse(
    val accountId: String = "",
    val oldState: String = "",
    val newState: String = "",
    val created: Map<String, JsonObject> = emptyMap(),
    val updated: Map<String, JsonObject?> = emptyMap(),
    val destroyed: List<String> = emptyList(),
    val notCreated: Map<String, JsonObject> = emptyMap(),
    val notUpdated: Map<String, JsonObject> = emptyMap(),
    val notDestroyed: Map<String, JsonObject> = emptyMap(),
)

internal data object CalendarEventSetMethod :
    JmapMethod<CalendarEventSetArgs, CalendarEventSetResponse> {
    override val name: String = "CalendarEvent/set"
    override val capability: String = JmapCapabilities.CALENDARS
    override val argumentsSerializer = CalendarEventSetArgs.serializer()
    override val responseSerializer = CalendarEventSetResponse.serializer()
}

@Serializable
internal data class CalendarEventParseArgs(val accountId: String, val blobIds: List<String>)

@Serializable
internal data class CalendarEventParseResponse(
    val accountId: String = "",
    val parsed: Map<String, JsonElement> = emptyMap(),
    val notParsable: List<String> = emptyList(),
    val notFound: List<String> = emptyList(),
)

internal data object CalendarEventParseMethod :
    JmapMethod<CalendarEventParseArgs, CalendarEventParseResponse> {
    override val name: String = "CalendarEvent/parse"
    override val capability: String = JmapCapabilities.CALENDARS
    override val argumentsSerializer = CalendarEventParseArgs.serializer()
    override val responseSerializer = CalendarEventParseResponse.serializer()
}

@Serializable
internal data class CalendarSetArgs(
    val accountId: String,
    val create: Map<String, JsonObject>? = null,
    val destroy: List<String>? = null,
    val onSuccessSetIsDefault: String? = null,
    val onDestroyRemoveEvents: Boolean? = null,
)

@Serializable
internal data class CalendarSetResponse(
    val accountId: String = "",
    val oldState: String = "",
    val newState: String = "",
    val created: Map<String, JsonObject> = emptyMap(),
    val destroyed: List<String> = emptyList(),
    val notCreated: Map<String, JsonObject> = emptyMap(),
    val notDestroyed: Map<String, JsonObject> = emptyMap(),
)

internal data object CalendarSetMethod : JmapMethod<CalendarSetArgs, CalendarSetResponse> {
    override val name: String = "Calendar/set"
    override val capability: String = JmapCapabilities.CALENDARS
    override val argumentsSerializer = CalendarSetArgs.serializer()
    override val responseSerializer = CalendarSetResponse.serializer()
}

internal const val CALENDAR_EVENT_QUERY_LIMIT: Int = 1_000

internal val CALENDAR_EVENT_PROPERTIES: List<String> =
    listOf(
        "id",
        "@type",
        "uid",
        "calendarIds",
        "title",
        "description",
        "start",
        "duration",
        "timeZone",
        "showWithoutTime",
        "utcStart",
        "utcEnd",
        "status",
        "freeBusyStatus",
        "participants",
        "alerts",
        "useDefaultAlerts",
        "recurrenceRule",
        "recurrenceOverrides",
        "excludedRecurrenceRule",
        "recurrenceId",
        "replyTo",
        "organizerCalendarAddress",
        "sequence",
        "locations",
        "virtualLocations",
        "progress",
        "due",
        "priority",
        "percentComplete",
        "links",
        "created",
        "updated",
    )
