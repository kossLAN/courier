package dev.kosslan.mail

import android.graphics.Color
import dev.kosslan.mail.core.data.avatar.senderFaviconDomain
import kotlin.math.absoluteValue

internal fun notificationInitials(name: String, email: String): String {
    if (name.isNotBlank()) {
        val parts = name.trim().split(WHITESPACE)
        return if (parts.size >= 2) {
            "${parts.first().first()}${parts.last().first()}".uppercase()
        } else {
            name.take(2).uppercase()
        }
    }
    return email.firstOrNull()?.uppercase() ?: "?"
}

internal fun notificationAvatarColor(name: String, email: String): Int {
    var hash = 0
    (name.ifBlank { email }).forEach { character ->
        hash = character.code + ((hash shl HASH_SHIFT_BITS) - hash)
    }
    val hue = (hash.toLong().absoluteValue % HUE_RANGE).toFloat()
    return Color.HSVToColor(floatArrayOf(hue, AVATAR_SATURATION, AVATAR_VALUE))
}

internal fun notificationFaviconDomain(email: String?): String? = senderFaviconDomain(email)

private val WHITESPACE = Regex("\\s+")
private const val HASH_SHIFT_BITS = 5
private const val HUE_RANGE = 360
private const val AVATAR_SATURATION = 0.7f
private const val AVATAR_VALUE = 0.5f
