package dev.kosslan.mail.core.ui

/** Bytes that may satisfy an inline `cid:` request without network access. */
public data class EmailInlineResource(public val mediaType: String, public val bytes: ByteArray)
