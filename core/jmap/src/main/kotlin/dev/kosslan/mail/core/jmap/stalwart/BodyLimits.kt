package dev.kosslan.mail.core.jmap.stalwart

/**
 * Body-fetch arguments proven against Stalwart's Email/get implementation.
 *
 * Fetching every body value with a 512 KB ceiling preserves the RN read-path
 * behavior while bounding protocol responses for unusually large messages.
 */
public object BodyLimits {
    /** Maximum decoded bytes requested for each body value. */
    public const val MAX_BODY_VALUE_BYTES: Int = 512_000

    /** Whether Email/get should return every body value referenced by the MIME tree. */
    public const val FETCH_ALL_BODY_VALUES: Boolean = true
}
