package dev.kosslan.mail.core.data.filter

import dev.kosslan.mail.core.common.AppResult

/** Field inspected by one visual mail-filter condition. */
public enum class FilterConditionField {
    /** Sender address. */
    FROM,

    /** Any recipient address. */
    TO,

    /** Carbon-copy recipient address. */
    CC,

    /** Message subject. */
    SUBJECT,

    /** Named message header. */
    HEADER,

    /** Message size in bytes. */
    SIZE,

    /** Plain or HTML message body. */
    BODY,
}

/** Comparison applied by one visual mail-filter condition. */
public enum class FilterComparator {
    /** Value includes the operand. */
    CONTAINS,

    /** Value excludes the operand. */
    NOT_CONTAINS,

    /** Value equals the operand. */
    IS,

    /** Value does not equal the operand. */
    NOT_IS,

    /** Value begins with the operand. */
    STARTS_WITH,

    /** Value ends with the operand. */
    ENDS_WITH,

    /** Value matches the regular-expression operand. */
    MATCHES,

    /** Numeric value is greater than the operand. */
    GREATER_THAN,

    /** Numeric value is less than the operand. */
    LESS_THAN,
}

/** Action performed when a visual mail filter matches. */
public enum class FilterActionType {
    /** Move the message to a mailbox. */
    MOVE,

    /** Copy the message to a mailbox. */
    COPY,

    /** Redirect the message to another address. */
    FORWARD,

    /** Mark the message as read. */
    MARK_READ,

    /** Mark the message as starred. */
    STAR,

    /** Add a mailbox label. */
    ADD_LABEL,

    /** Discard the message silently. */
    DISCARD,

    /** Reject the message with a response. */
    REJECT,

    /** Keep the message in its default delivery mailbox. */
    KEEP,

    /** Stop evaluating subsequent rules. */
    STOP,
}

/** Ownership of a parsed rule and whether the visual editor may change it. */
public enum class FilterOrigin {
    /** Rule generated and owned by this client. */
    COURIER,

    /** Parsed rule owned by another client. */
    EXTERNAL,

    /** Unrecognized content preserved as an opaque block. */
    OPAQUE,
}

/** Whether every or any condition must match. */
public enum class FilterMatchType {
    /** Every condition must match. */
    ALL,

    /** At least one condition must match. */
    ANY,
}

/** One structured predicate in the visual rule builder. */
public data class FilterCondition(
    public val field: FilterConditionField,
    public val comparator: FilterComparator,
    public val value: String,
    public val headerName: String? = null,
)

/** One structured operation in the visual rule builder. */
public data class FilterAction(public val type: FilterActionType, public val value: String? = null)

/** One editable Courier rule or read-only externally-owned rule. */
public data class FilterRule(
    public val id: String,
    public val name: String,
    public val enabled: Boolean = true,
    public val matchType: FilterMatchType = FilterMatchType.ALL,
    public val conditions: List<FilterCondition> = emptyList(),
    public val actions: List<FilterAction> = emptyList(),
    public val stopProcessing: Boolean = true,
    public val origin: FilterOrigin? = null,
    public val originLabel: String? = null,
    public val rawBlock: String? = null,
) {
    /** Whether this rule may be changed by the Courier visual editor. */
    public val isReadOnly: Boolean
        get() = origin == FilterOrigin.EXTERNAL || origin == FilterOrigin.OPAQUE
}

/** RFC 9661 limits and extensions relevant to filter editing. */
public data class FilterCapabilities(
    public val implementation: String,
    public val maxSizeScriptName: Long?,
    public val maxSizeScript: Long?,
    public val maxNumberScripts: Long?,
    public val maxNumberRedirects: Long?,
    public val sieveExtensions: List<String>,
    public val notificationMethods: List<String>,
    public val externalLists: List<String>,
)

/** Legacy vacation block embedded in an older Courier-managed script. */
public data class EmbeddedVacationSettings(
    public val isEnabled: Boolean,
    public val subject: String,
    public val textBody: String,
)

/** Loaded script state shared by the visual and raw editors. */
public data class FilterSnapshot(
    public val capabilities: FilterCapabilities?,
    public val activeScriptId: String?,
    public val rules: List<FilterRule>,
    public val isOpaque: Boolean,
    public val rawScript: String,
    public val externalRequires: List<String>,
    public val embeddedVacation: EmbeddedVacationSettings? = null,
)

/** Complete editor state needed to save without altering external blocks. */
public data class FilterSaveRequest(
    public val activeScriptId: String?,
    public val rules: List<FilterRule>,
    public val useRawEditor: Boolean,
    public val rawScript: String,
    public val externalRequires: List<String>,
    public val embeddedVacation: EmbeddedVacationSettings? = null,
)

/** Server identity and content after a successful script save. */
public data class FilterSaveResult(public val activeScriptId: String, public val rawScript: String)

/** Result of server-side RFC 9661 script validation. */
public data class FilterValidation(
    public val isValid: Boolean,
    public val errors: List<String> = emptyList(),
)

/** RFC 8621 vacation responder settings normalized for editing. */
public data class VacationSettings(
    public val isEnabled: Boolean = false,
    public val fromDate: String? = null,
    public val toDate: String? = null,
    public val subject: String = "",
    public val textBody: String = "",
    public val htmlBody: String? = null,
)

/** Feature-facing Sieve rules and VacationResponse boundary. */
public interface FilterRepository {
    /** Whether RFC 9661 Sieve is advertised by this account. */
    public val isSupported: Boolean

    /** Whether RFC 8621 VacationResponse is advertised by this account. */
    public val isVacationSupported: Boolean

    /** Loads the active non-vacation script and parses it for both editor modes. */
    public suspend fun loadFilters(): AppResult<FilterSnapshot>

    /** Generates or preserves raw content, then creates or updates the active script. */
    public suspend fun saveFilters(request: FilterSaveRequest): AppResult<FilterSaveResult>

    /** Validates raw Sieve content without storing or activating it. */
    public suspend fun validateScript(content: String): AppResult<FilterValidation>

    /** Loads the server-managed VacationResponse singleton. */
    public suspend fun loadVacation(): AppResult<VacationSettings>

    /** Saves the server-managed VacationResponse singleton. */
    public suspend fun saveVacation(settings: VacationSettings): AppResult<Unit>
}
