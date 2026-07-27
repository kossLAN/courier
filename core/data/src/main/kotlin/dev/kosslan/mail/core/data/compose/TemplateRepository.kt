package dev.kosslan.mail.core.data.compose

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.common.Clock
import dev.kosslan.mail.core.model.EmailTemplate
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject

/** Local reusable compose templates and webmail-compatible JSON transfer. */
public interface TemplateRepository {
    /** Templates sorted for display by the account database. */
    public val templates: Flow<List<EmailTemplate>>

    /** Inserts or replaces one template. */
    public suspend fun save(template: EmailTemplate): AppResult<Unit>

    /** Permanently removes one template. */
    public suspend fun delete(id: String): AppResult<Unit>

    /** Exports the RN/webmail version-one JSON shape. */
    public suspend fun exportJson(): AppResult<String>

    /** Imports valid entries from an RN/webmail template JSON document. */
    public suspend fun importJson(value: String): AppResult<Int>
}

internal class DefaultTemplateRepository(
    private val storage: TemplateStorage,
    private val clock: Clock,
    private val idFactory: () -> String,
    private val json: Json = TEMPLATE_JSON,
) : TemplateRepository {
    override val templates: Flow<List<EmailTemplate>> = storage.templates

    override suspend fun save(template: EmailTemplate): AppResult<Unit> =
        storageResult { storage.save(template) }

    override suspend fun delete(id: String): AppResult<Unit> = storageResult { storage.delete(id) }

    override suspend fun exportJson(): AppResult<String> = try {
        val payload =
            buildJsonObject {
                put("version", JsonPrimitive(TEMPLATE_VERSION))
                put(
                    "templates",
                    buildJsonArray {
                        storage.current().forEach { template -> add(template.toJson()) }
                    },
                )
            }
        AppResult.Success(json.encodeToString(JsonObject.serializer(), payload))
    } catch (error: IllegalStateException) {
        AppResult.Failure(AppError.Storage(error.message))
    }

    override suspend fun importJson(value: String): AppResult<Int> = try {
        val root = json.parseToJsonElement(value).jsonObject
        val entries =
            root["templates"] as? JsonArray
                ?: throw SerializationException("Expected a templates array")
        val existingIds = storage.current().mapTo(mutableSetOf(), EmailTemplate::id)
        var count = 0
        entries.forEach { element ->
            val template =
                (element as? JsonObject)?.toTemplate(
                    existingIds = existingIds,
                    now = Instant.ofEpochMilli(clock.nowEpochMillis()),
                    idFactory = idFactory,
                )
            if (template != null) {
                storage.save(template)
                existingIds += template.id
                count += 1
            }
        }
        AppResult.Success(count)
    } catch (error: SerializationException) {
        AppResult.Failure(AppError.Protocol(error.message))
    } catch (error: IllegalArgumentException) {
        AppResult.Failure(AppError.Protocol(error.message))
    } catch (error: IllegalStateException) {
        AppResult.Failure(AppError.Storage(error.message))
    }
}

private fun EmailTemplate.toJson(): JsonObject = buildJsonObject {
    put("id", JsonPrimitive(id))
    put("name", JsonPrimitive(name))
    put("subject", JsonPrimitive(subject))
    put("body", JsonPrimitive(body))
    put("category", JsonPrimitive(category))
    put("isFavorite", JsonPrimitive(isFavorite))
    put("createdAt", JsonPrimitive(createdAt.toString()))
    put("updatedAt", JsonPrimitive(updatedAt.toString()))
}

private fun JsonObject.toTemplate(
    existingIds: Set<String>,
    now: Instant,
    idFactory: () -> String,
): EmailTemplate? {
    val name = string("name")
    val body = string("body")
    return if (name == null || body == null) {
        null
    } else {
        val requestedId = string("id") ?: idFactory()
        val id = if (requestedId in existingIds) idFactory() else requestedId
        EmailTemplate(
            id = id,
            name = name,
            subject = string("subject").orEmpty(),
            body = body,
            category = string("category").orEmpty(),
            isFavorite = boolean("isFavorite"),
            createdAt = string("createdAt").toInstantOr(now),
            updatedAt = string("updatedAt").toInstantOr(now),
        )
    }
}

private fun JsonObject.string(key: String): String? =
    (get(key) as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.content

private fun JsonObject.boolean(key: String): Boolean =
    (get(key) as? JsonPrimitive)?.content?.toBooleanStrictOrNull() ?: false

private fun String?.toInstantOr(fallback: Instant): Instant =
    this?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: fallback

private suspend fun storageResult(block: suspend () -> Unit): AppResult<Unit> = try {
    block()
    AppResult.Success(Unit)
} catch (error: IllegalStateException) {
    AppResult.Failure(AppError.Storage(error.message))
}

private val TEMPLATE_JSON = Json { prettyPrint = true }
private const val TEMPLATE_VERSION = 1
