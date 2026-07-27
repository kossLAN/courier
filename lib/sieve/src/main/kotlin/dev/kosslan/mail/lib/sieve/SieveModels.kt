package dev.kosslan.mail.lib.sieve

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** RFC 9661 script summary returned by JMAP. */
public data class SieveScript(
    public val id: String,
    public val name: String,
    public val blobId: String,
    public val isActive: Boolean,
)

/** Sieve account limits and advertised extensions. */
public data class SieveCapabilities(
    public val implementation: String,
    public val maxSizeScript: Long,
    public val sieveExtensions: List<String>,
    public val notificationMethods: List<String>,
    public val externalLists: List<String>,
)

/** Field inspected by one visual filter condition. */
@Serializable
public enum class FilterConditionField {
    @SerialName("from")
    FROM,

    @SerialName("to")
    TO,

    @SerialName("cc")
    CC,

    @SerialName("subject")
    SUBJECT,

    @SerialName("header")
    HEADER,

    @SerialName("size")
    SIZE,

    @SerialName("body")
    BODY,
}

/** Comparator applied by one visual filter condition. */
@Serializable
public enum class FilterComparator {
    @SerialName("contains")
    CONTAINS,

    @SerialName("not_contains")
    NOT_CONTAINS,

    @SerialName("is")
    IS,

    @SerialName("not_is")
    NOT_IS,

    @SerialName("starts_with")
    STARTS_WITH,

    @SerialName("ends_with")
    ENDS_WITH,

    @SerialName("matches")
    MATCHES,

    @SerialName("greater_than")
    GREATER_THAN,

    @SerialName("less_than")
    LESS_THAN,
}

/** Operation performed when a visual filter matches. */
@Serializable
public enum class FilterActionType {
    @SerialName("move")
    MOVE,

    @SerialName("copy")
    COPY,

    @SerialName("forward")
    FORWARD,

    @SerialName("mark_read")
    MARK_READ,

    @SerialName("star")
    STAR,

    @SerialName("add_label")
    ADD_LABEL,

    @SerialName("discard")
    DISCARD,

    @SerialName("reject")
    REJECT,

    @SerialName("keep")
    KEEP,

    @SerialName("stop")
    STOP,
}

/** Whether a rule is editable by Courier or preserved from another author. */
@Serializable
public enum class FilterOrigin {
    @SerialName("courier")
    COURIER,

    @SerialName("external")
    EXTERNAL,

    @SerialName("opaque")
    OPAQUE,
}

/** Whether every or any condition must match. */
@Serializable
public enum class FilterMatchType {
    @SerialName("all")
    ALL,

    @SerialName("any")
    ANY,
}

/** One structured filter predicate. */
@Serializable
public data class FilterCondition(
    public val field: FilterConditionField,
    public val comparator: FilterComparator,
    public val value: String,
    public val headerName: String? = null,
)

/** One structured filter operation. */
@Serializable
public data class FilterAction(public val type: FilterActionType, public val value: String? = null)

/** One editable or preserved Sieve rule. */
@Serializable
public data class FilterRule(
    public val id: String,
    public val name: String,
    public val enabled: Boolean,
    public val matchType: FilterMatchType,
    public val conditions: List<FilterCondition>,
    public val actions: List<FilterAction>,
    public val stopProcessing: Boolean,
    public val origin: FilterOrigin? = null,
    public val originLabel: String? = null,
    public val rawBlock: String? = null,
)

/** Vacation values embedded in Courier metadata. */
@Serializable
public data class VacationSieveConfig(
    public val isEnabled: Boolean,
    public val subject: String,
    public val textBody: String,
)

/** Versioned metadata embedded at the start of Courier-authored scripts. */
@Serializable
public data class FilterMetadata(
    public val version: Int,
    public val rules: List<FilterRule>,
    public val vacation: VacationSieveConfig? = null,
)

/** Parsed visual rules plus external preservation data. */
public data class SieveParseResult(
    public val rules: List<FilterRule>,
    public val isOpaque: Boolean,
    public val vacation: VacationSieveConfig? = null,
    public val externalRequires: List<String> = emptyList(),
)

/** Additional require tokens owned by preserved external content. */
public data class SieveGenerateOptions(public val externalRequires: List<String> = emptyList())
