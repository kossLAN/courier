package dev.kosslan.mail.core.data.calendar

import java.time.Duration
import java.time.LocalDateTime
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal fun JsonObject.allOccurrenceChanges(
    occurrenceStart: LocalDateTime,
    changes: JsonObject,
): JsonObject {
    val editedOccurrenceStart = changes.localDateTime("start")
    val masterStart = localDateTime("start")
    return if (editedOccurrenceStart == null || masterStart == null) {
        changes
    } else {
        val shift = Duration.between(occurrenceStart, editedOccurrenceStart)
        JsonObject(
            buildMap {
                changes.forEach(::put)
                put("start", JsonPrimitive(masterStart.plus(shift).format(WIRE_DATE_TIME)))
                if (!shift.isZero) {
                    put(
                        "recurrenceOverrides",
                        JsonObject(rawOverrides().shiftKeys(shift)),
                    )
                }
            },
        )
    }
}

private fun Map<String, JsonElement>.shiftKeys(shift: Duration): Map<String, JsonElement> =
    map { (key, value) ->
        val shiftedKey =
            key
                .toLocalDateTimeOrNull()
                ?.plus(shift)
                ?.format(WIRE_DATE_TIME)
                ?: key
        shiftedKey to value
    }.toMap()
