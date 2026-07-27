package dev.kosslan.mail.core.common

import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.SecureRandom

/**
 * New authenticator-app enrollment generated locally for Stalwart.
 *
 * The server verifies the user's first six-digit code; the client never stores
 * the shared secret after enrollment.
 */
public data class TotpEnrollment(
    /** RFC 4648 base32 secret without padding. */
    public val secret: String,
    /** Secret grouped in fours for manual entry. */
    public val formattedSecret: String,
    /** `otpauth://` URI accepted by authenticator apps and Stalwart. */
    public val url: String,
)

/** Generates a 160-bit TOTP enrollment matching the React Native client. */
public fun generateTotpEnrollment(accountLabel: String): TotpEnrollment = createTotpEnrollment(
    accountLabel,
    SecureRandom.getInstanceStrong().generateSeed(TOTP_SECRET_BYTES),
)

internal fun createTotpEnrollment(accountLabel: String, secretBytes: ByteArray): TotpEnrollment {
    require(secretBytes.size == TOTP_SECRET_BYTES) {
        "TOTP secrets must contain $TOTP_SECRET_BYTES bytes"
    }
    val secret = encodeTotpSecret(secretBytes)
    val label = accountLabel.ifBlank { DEFAULT_ACCOUNT_LABEL }
    val url =
        buildString {
            append("otpauth://totp/")
            append(urlEncode(TOTP_ISSUER))
            append(':')
            append(urlEncode(label))
            append("?secret=")
            append(secret)
            append("&issuer=")
            append(urlEncode(TOTP_ISSUER))
            append("&algorithm=SHA1&digits=6&period=30")
        }
    return TotpEnrollment(
        secret = secret,
        formattedSecret = secret.chunked(TOTP_SECRET_GROUP_SIZE).joinToString(" "),
        url = url,
    )
}

internal fun encodeTotpSecret(bytes: ByteArray): String = buildString {
    var bits = 0
    var value = 0
    bytes.forEach { byte ->
        value = (value shl Byte.SIZE_BITS) or (byte.toInt() and BYTE_MASK)
        bits += Byte.SIZE_BITS
        while (bits >= BASE32_BITS) {
            append(BASE32_ALPHABET[(value ushr (bits - BASE32_BITS)) and BASE32_MASK])
            bits -= BASE32_BITS
        }
    }
    if (bits > 0) {
        append(BASE32_ALPHABET[(value shl (BASE32_BITS - bits)) and BASE32_MASK])
    }
}

private fun urlEncode(value: String): String = URLEncoder
    .encode(value, StandardCharsets.UTF_8)
    .replace("+", "%20")

private const val BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
private const val TOTP_ISSUER = "Stalwart"
private const val DEFAULT_ACCOUNT_LABEL = "account"
private const val TOTP_SECRET_BYTES = 20
private const val TOTP_SECRET_GROUP_SIZE = 4
private const val BASE32_BITS = 5
private const val BASE32_MASK = 31
private const val BYTE_MASK = 255
