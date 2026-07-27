package dev.kosslan.mail.core.jmap

import java.nio.charset.StandardCharsets
import java.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** Capability URNs used by JMAP request negotiation and session lookup. */
public object JmapCapabilities {
    /** RFC 8620 core capability. */
    public const val CORE: String = "urn:ietf:params:jmap:core"

    /** RFC 8621 mail capability. */
    public const val MAIL: String = "urn:ietf:params:jmap:mail"

    /** JMAP Calendars capability advertised by Stalwart. */
    public const val CALENDARS: String = "urn:ietf:params:jmap:calendars"

    /** JMAP Contacts capability advertised by Stalwart. */
    public const val CONTACTS: String = "urn:ietf:params:jmap:contacts"

    /** RFC 9661 Sieve capability. */
    public const val SIEVE: String = "urn:ietf:params:jmap:sieve"

    /** RFC 8621 vacation response capability. */
    public const val VACATION_RESPONSE: String = "urn:ietf:params:jmap:vacationresponse"

    /** JMAP FileNode capability advertised by Stalwart. */
    public const val FILES: String = "urn:ietf:params:jmap:filenode"

    /** RFC 9670 principals capability. */
    public const val PRINCIPALS: String = "urn:ietf:params:jmap:principals"

    /** RFC 9670 owner extension required for shared object properties. */
    public const val PRINCIPALS_OWNER: String = "urn:ietf:params:jmap:principals:owner"

    /** RFC 9425 quota capability. */
    public const val QUOTA: String = "urn:ietf:params:jmap:quota"

    /** RFC 8621 mail submission capability. */
    public const val SUBMISSION: String = "urn:ietf:params:jmap:submission"

    /** Stalwart account-security extension capability. */
    public const val STALWART: String = "urn:stalwart:jmap"
}

/**
 * Per-account metadata from an RFC 8620 session document.
 *
 * @property name server-provided display name
 * @property isPersonal whether this account belongs to the authenticated user
 * @property isReadOnly whether all data in the account is read-only
 * @property accountCapabilities capabilities available for this account
 */
@Serializable
public data class JmapAccount(
    public val name: String,
    public val isPersonal: Boolean,
    public val isReadOnly: Boolean,
    public val accountCapabilities: Map<String, JsonObject> = emptyMap(),
)

/**
 * RFC 8620 session discovery document.
 *
 * URL properties may contain RFC 6570 templates and must not be parsed by URL
 * implementations that normalize braces before substitution.
 *
 * @property apiUrl endpoint for JMAP method calls
 * @property downloadUrl RFC 6570 blob download template
 * @property uploadUrl RFC 6570 blob upload template
 * @property eventSourceUrl RFC 6570 state-change event source template
 * @property primaryAccounts primary account id keyed by capability
 * @property accounts account metadata keyed by account id
 * @property capabilities server-wide capabilities
 * @property state session state token
 * @property username authenticated user identifier when supplied
 */
@Serializable
public data class JmapSession(
    public val apiUrl: String,
    public val downloadUrl: String,
    public val uploadUrl: String,
    public val eventSourceUrl: String,
    public val primaryAccounts: Map<String, String>,
    public val accounts: Map<String, JmapAccount>,
    public val capabilities: Map<String, JsonObject>,
    public val state: String,
    public val username: String? = null,
)

/** Authentication material used for a single account's JMAP transport. */
public sealed interface Credentials {
    /** HTTP Basic credentials. */
    public data class Basic(
        /** Account login name. */
        public val username: String,
        /** Account password. */
        public val password: String,
    ) : Credentials

    /** HTTP Bearer token bundle, optionally carrying OAuth refresh material. */
    public data class Bearer(
        /** Current token bundle. */
        public val tokens: OAuthTokens,
    ) : Credentials {
        /** Creates non-refreshable credentials from a static bearer token. */
        public constructor(accessToken: String) : this(OAuthTokens(accessToken = accessToken))
    }
}

internal fun Credentials.authorizationHeader(): String = when (this) {
    is Credentials.Basic -> {
        val bytes = "$username:$password".toByteArray(StandardCharsets.UTF_8)
        "Basic ${Base64.getEncoder().encodeToString(bytes)}"
    }

    is Credentials.Bearer -> "Bearer ${tokens.accessToken}"
}

/**
 * Successful JMAP blob upload metadata.
 *
 * @property blobId server-assigned blob id
 * @property size uploaded size in bytes
 * @property type media type recorded by the server
 */
public data class BlobUpload(
    public val blobId: String,
    public val size: Long,
    public val type: String,
)
