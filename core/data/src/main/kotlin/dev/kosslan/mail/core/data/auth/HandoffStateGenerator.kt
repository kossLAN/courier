package dev.kosslan.mail.core.data.auth

import java.security.SecureRandom
import java.util.Base64

/** Creates unpredictable state values for browser authentication handoffs. */
public fun interface HandoffStateGenerator {
    /** Returns a new URL-safe, single-use state value. */
    public fun create(): String
}

/** [SecureRandom]-backed 256-bit handoff state generator. */
public class SecureHandoffStateGenerator : HandoffStateGenerator {
    private val secureRandom: SecureRandom = SecureRandom()

    override fun create(): String {
        val bytes = ByteArray(STATE_BYTES)
        secureRandom.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }
}

private const val STATE_BYTES: Int = 32
