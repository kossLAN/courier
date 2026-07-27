package dev.kosslan.mail.lib.vcard

import kotlinx.serialization.json.JsonObject

/**
 * Finds incoming cards whose email address already belongs to an existing card.
 *
 * @return incoming list index to existing contact id
 */
public fun detectDuplicates(
    existing: List<JsonObject>,
    incoming: List<JsonObject>,
): Map<Int, String> {
    val existingEmails =
        buildMap {
            existing.forEach { card ->
                val id = card.string("id") ?: return@forEach
                card.objectValues("emails").forEach { email ->
                    email.string("address")?.lowercase()?.let { put(it, id) }
                }
            }
        }
    return buildMap {
        incoming.forEachIndexed { index, card ->
            card.objectValues("emails")
                .firstNotNullOfOrNull { email ->
                    email.string("address")?.lowercase()?.let(existingEmails::get)
                }?.let { put(index, it) }
        }
    }
}
