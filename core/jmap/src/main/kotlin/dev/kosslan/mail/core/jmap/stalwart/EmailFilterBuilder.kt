package dev.kosslan.mail.core.jmap.stalwart

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/**
 * Builds Stalwart-compatible Email/query filters.
 *
 * Stalwart silently drops a FilterOperator's nested conditions when operator
 * fields are merged into the same object as `inMailbox`. The server-tested
 * shape is an explicit outer AND containing the mailbox condition and the
 * original operator. This behavior is retained from the RN email API.
 */
public object EmailFilterBuilder {
    /** Combines [mailboxId] with [userFilter] without creating a hybrid filter object. */
    public fun build(mailboxId: String, userFilter: JsonObject?): JsonObject {
        val mailboxCondition =
            buildJsonObject {
                put(IN_MAILBOX, JsonPrimitive(mailboxId))
            }
        return when {
            userFilter == null || userFilter.isEmpty() -> mailboxCondition

            OPERATOR in userFilter ->
                buildJsonObject {
                    put(OPERATOR, JsonPrimitive(AND))
                    put(CONDITIONS, JsonArray(listOf(mailboxCondition, userFilter)))
                }

            else ->
                buildJsonObject {
                    put(IN_MAILBOX, JsonPrimitive(mailboxId))
                    userFilter.forEach(::put)
                }
        }
    }
}

private const val IN_MAILBOX: String = "inMailbox"
private const val OPERATOR: String = "operator"
private const val CONDITIONS: String = "conditions"
private const val AND: String = "AND"
