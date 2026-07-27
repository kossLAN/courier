package dev.kosslan.mail.core.data.calendar

import dev.kosslan.mail.core.database.AccountMailStore
import dev.kosslan.mail.core.database.StoredContactCard
import dev.kosslan.mail.lib.jscalendar.BirthdayAnniversary
import dev.kosslan.mail.lib.jscalendar.BirthdayContact
import dev.kosslan.mail.lib.jscalendar.BirthdayDate
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.util.logging.Level
import java.util.logging.Logger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

internal fun interface BirthdayContactSource {
    fun observe(): Flow<List<BirthdayContact>>
}

internal object EmptyBirthdayContactSource : BirthdayContactSource {
    override fun observe(): Flow<List<BirthdayContact>> = flowOf(emptyList())
}

internal class DatabaseBirthdayContactSource(private val store: AccountMailStore) :
    BirthdayContactSource {
    override fun observe(): Flow<List<BirthdayContact>> = store.observeContactCards().map { cards ->
        cards.mapNotNull(StoredContactCard::toBirthdayContact)
    }
}

internal fun StoredContactCard.toBirthdayContact(): BirthdayContact? = try {
    val payload = Json.parseToJsonElement(payloadJson) as? JsonObject
    val anniversaries =
        (payload?.get("anniversaries") as? JsonObject)
            ?.mapNotNull { (key, value) ->
                val anniversary = value as? JsonObject ?: return@mapNotNull null
                val kind = anniversary.string("kind") ?: return@mapNotNull null
                val date = anniversary["date"]?.toBirthdayDate() ?: return@mapNotNull null
                key to BirthdayAnniversary(kind, date)
            }?.toMap()
            .orEmpty()
    BirthdayContact(
        id = "$accountId:$id",
        displayName = displayName,
        anniversaries = anniversaries,
    )
} catch (error: SerializationException) {
    BIRTHDAY_LOGGER.log(Level.WARNING, "Could not parse cached contact $accountId:$id", error)
    null
}

private fun JsonElement.toBirthdayDate(): BirthdayDate? = when (this) {
    is JsonPrimitive -> contentOrNull?.toBirthdayDate()
    is JsonObject -> toBirthdayDate()
    else -> null
}

private fun String.toBirthdayDate(): BirthdayDate? {
    val partial = PARTIAL_DATE.matchEntire(this)
    if (partial != null) {
        return BirthdayDate.Partial(
            month = partial.groupValues[1].toInt(),
            day = partial.groupValues[2].toInt(),
        )
    }
    return parseLocalDate() ?: parseInstant()
}

private fun JsonObject.toBirthdayDate(): BirthdayDate? = if (string("@type") == "Timestamp") {
    string("utc")?.parseInstant()
} else {
    val month = int("month")
    val day = int("day")
    if (month == null || day == null) {
        null
    } else {
        BirthdayDate.Partial(month, day, int("year"))
    }
}

private fun String.parseLocalDate(): BirthdayDate.Full? = try {
    BirthdayDate.Full(LocalDate.parse(this))
} catch (error: DateTimeException) {
    BIRTHDAY_LOGGER.log(Level.FINE, "Contact anniversary is not a local date", error)
    null
}

private fun String.parseInstant(): BirthdayDate.Timestamp? = try {
    BirthdayDate.Timestamp(Instant.parse(this))
} catch (error: DateTimeException) {
    BIRTHDAY_LOGGER.log(Level.FINE, "Contact anniversary is not a timestamp", error)
    null
}

private val PARTIAL_DATE: Regex = Regex("^--(\\d{2})-(\\d{2})$")
private val BIRTHDAY_LOGGER: Logger = Logger.getLogger(BirthdayContactSource::class.java.name)
