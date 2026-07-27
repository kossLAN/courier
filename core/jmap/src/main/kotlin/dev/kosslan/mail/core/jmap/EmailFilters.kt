package dev.kosslan.mail.core.jmap

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject

/** Boolean operator in an RFC 8620 filter tree. */
public enum class FilterOperator {
    /** Every child condition must match. */
    AND,

    /** At least one child condition must match. */
    OR,

    /** The child condition must not match. */
    NOT,
}

/** Typed filter accepted by mail queries. */
public sealed interface EmailFilter {
    /** One RFC 8621 FilterCondition. */
    public data class Condition(
        public val inMailbox: String? = null,
        public val hasKeyword: String? = null,
        public val notKeyword: String? = null,
        public val text: String? = null,
    ) : EmailFilter

    /** One RFC 8620 FilterOperator with nested [conditions]. */
    public data class Operator(
        public val operator: FilterOperator,
        public val conditions: List<EmailFilter>,
    ) : EmailFilter
}

/** Sort comparator accepted by Email/query. */
@Serializable
public data class EmailComparator(public val property: String, public val isAscending: Boolean)

/** Pagination, sorting, and filter choices for [MailApi.queryEmails]. */
public data class EmailQueryOptions(
    public val position: Int = 0,
    public val limit: Int = DEFAULT_EMAIL_QUERY_LIMIT,
    public val sort: List<EmailComparator> =
        listOf(EmailComparator(property = "receivedAt", isAscending = false)),
    public val filter: EmailFilter? = null,
)

internal fun EmailFilter.toJsonObject(): JsonObject = when (this) {
    is EmailFilter.Condition ->
        buildJsonObject {
            inMailbox?.let { put("inMailbox", JsonPrimitive(it)) }
            hasKeyword?.let { put("hasKeyword", JsonPrimitive(it)) }
            notKeyword?.let { put("notKeyword", JsonPrimitive(it)) }
            text?.let { put("text", JsonPrimitive(it)) }
        }

    is EmailFilter.Operator ->
        buildJsonObject {
            put("operator", JsonPrimitive(operator.name))
            put(
                "conditions",
                buildJsonArray {
                    conditions.forEach { add(it.toJsonObject()) }
                },
            )
        }
}

/** Default first-page size retained from the RN behavioral reference. */
public const val DEFAULT_EMAIL_QUERY_LIMIT: Int = 50
