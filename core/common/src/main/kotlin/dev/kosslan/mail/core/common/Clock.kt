package dev.kosslan.mail.core.common

/** Injectable source of wall-clock time for expiry and scheduling decisions. */
public fun interface Clock {
    /** Returns the current Unix epoch time in milliseconds. */
    public fun nowEpochMillis(): Long

    public companion object {
        /** Clock backed by the host system's wall clock. */
        public val System: Clock = Clock(java.lang.System::currentTimeMillis)
    }
}
