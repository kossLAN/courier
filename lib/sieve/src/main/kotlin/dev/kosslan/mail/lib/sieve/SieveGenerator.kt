@file:Suppress("CyclomaticComplexMethod", "ReturnCount") // Mirrors the tested RN generator table.

package dev.kosslan.mail.lib.sieve

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Generates Courier's metadata-prefixed Sieve representation.
 *
 * Rules owned by another client are appended from [FilterRule.rawBlock]
 * without modification and never enter the managed metadata block.
 */
public fun generateScript(
    rules: List<FilterRule>,
    vacation: VacationSieveConfig? = null,
    options: SieveGenerateOptions = SieveGenerateOptions(),
): String {
    val (externalRules, courierRules) =
        rules.partition { it.origin != null && it.origin != FilterOrigin.COURIER }
    val metadata =
        FilterMetadata(
            version = METADATA_VERSION,
            rules =
                courierRules.map { rule ->
                    rule.copy(origin = null, originLabel = null, rawBlock = null)
                },
            vacation = vacation?.takeIf(VacationSieveConfig::isEnabled),
        )
    val lines =
        mutableListOf(
            METADATA_BEGIN,
            metadataJson.encodeToString(metadata),
            METADATA_END,
            "",
        )
    lines.addRequires(courierRules, vacation, options.externalRequires)
    lines.addVacation(vacation)
    courierRules.filter(FilterRule::enabled).forEach { lines.addRule(it) }
    lines.addExternalRules(externalRules)
    lines.add("")
    return lines.joinToString("\n")
}

private fun MutableList<String>.addRequires(
    rules: List<FilterRule>,
    vacation: VacationSieveConfig?,
    externalRequires: List<String>,
) {
    val requires = (computeRequires(rules, vacation) + externalRequires).toSortedSet()
    if (requires.isNotEmpty()) {
        add(requires.joinToString(prefix = "require [", postfix = "];") { "\"$it\"" })
    }
}

private fun MutableList<String>.addVacation(vacation: VacationSieveConfig?) {
    if (vacation?.isEnabled != true) return
    add("")
    add("# Vacation auto-reply")
    val subject =
        vacation.subject
            .takeIf(String::isNotEmpty)
            ?.let { ":subject \"${it.sieveEscaped()}\" " }
            .orEmpty()
    add("vacation $subject\"${vacation.textBody.sieveEscaped()}\";")
}

private fun MutableList<String>.addRule(rule: FilterRule) {
    if (rule.conditions.isEmpty() || rule.actions.isEmpty()) return
    add("")
    add("# Rule: ${rule.name}")
    val generatedConditions = rule.conditions.map(FilterCondition::toSieve)
    val predicate =
        when (generatedConditions.size) {
            1 -> generatedConditions.single()

            else -> {
                val wrapper = if (rule.matchType == FilterMatchType.ALL) "allof" else "anyof"
                generatedConditions.joinToString(prefix = "$wrapper(", postfix = ")")
            }
        }
    val actions = rule.actions.map(FilterAction::toSieve).toMutableList()
    if (rule.stopProcessing && rule.actions.lastOrNull()?.type !in TERMINAL_ACTIONS) {
        actions.add("stop;")
    }
    add("if $predicate {")
    actions.forEach { add("    $it") }
    add("}")
}

private fun MutableList<String>.addExternalRules(rules: List<FilterRule>) {
    val blocks = rules.mapNotNull(FilterRule::rawBlock)
    if (blocks.isEmpty()) return
    add("")
    add(EXTERNAL_RULES_HEADER)
    blocks.forEach { add(it.trimEnd()) }
}

private fun computeRequires(rules: List<FilterRule>, vacation: VacationSieveConfig?): Set<String> =
    buildSet {
        if (vacation?.isEnabled == true) add("vacation")
        rules.filter(FilterRule::enabled).forEach { rule ->
            if (rule.conditions.any { it.field == FilterConditionField.BODY }) add("body")
            rule.actions.forEach { action ->
                when (action.type) {
                    FilterActionType.MOVE -> add("fileinto")

                    FilterActionType.COPY -> {
                        add("fileinto")
                        add("copy")
                    }

                    FilterActionType.MARK_READ,
                    FilterActionType.STAR,
                    FilterActionType.ADD_LABEL,
                    -> add("imap4flags")

                    FilterActionType.REJECT -> add("reject")

                    FilterActionType.FORWARD,
                    FilterActionType.DISCARD,
                    FilterActionType.KEEP,
                    FilterActionType.STOP,
                    -> Unit
                }
            }
        }
    }

private fun FilterCondition.toSieve(): String {
    if (field == FilterConditionField.SIZE) {
        val operator = if (comparator == FilterComparator.GREATER_THAN) ":over" else ":under"
        return "size $operator $value"
    }
    if (field == FilterConditionField.BODY) {
        val match = if (comparator == FilterComparator.IS) ":is" else ":contains"
        return "body $match \"${value.sieveEscaped()}\""
    }
    val header =
        if (field == FilterConditionField.HEADER) {
            headerName ?: "X-Unknown"
        } else {
            HEADER_NAMES.getValue(field)
        }
    val escaped = value.sieveEscaped()
    return when (comparator) {
        FilterComparator.CONTAINS -> "header :contains \"$header\" \"$escaped\""

        FilterComparator.NOT_CONTAINS -> "not header :contains \"$header\" \"$escaped\""

        FilterComparator.IS -> "header :is \"$header\" \"$escaped\""

        FilterComparator.NOT_IS -> "not header :is \"$header\" \"$escaped\""

        FilterComparator.STARTS_WITH -> "header :matches \"$header\" \"$escaped*\""

        FilterComparator.ENDS_WITH -> "header :matches \"$header\" \"*$escaped\""

        FilterComparator.MATCHES -> "header :matches \"$header\" \"$escaped\""

        FilterComparator.GREATER_THAN,
        FilterComparator.LESS_THAN,
        -> "header :contains \"$header\" \"$escaped\""
    }
}

private fun FilterAction.toSieve(): String = when (type) {
    FilterActionType.MOVE -> "fileinto \"${value.orEmpty().sieveEscaped()}\";"
    FilterActionType.COPY -> "fileinto :copy \"${value.orEmpty().sieveEscaped()}\";"
    FilterActionType.FORWARD -> "redirect \"${value.orEmpty().sieveEscaped()}\";"
    FilterActionType.MARK_READ -> "addflag \"\\\\Seen\";"
    FilterActionType.STAR -> "addflag \"\\\\Flagged\";"
    FilterActionType.ADD_LABEL -> "addflag \"\$label:${value.orEmpty().sieveEscaped()}\";"
    FilterActionType.DISCARD -> "discard;"
    FilterActionType.REJECT -> "reject \"${value.orEmpty().sieveEscaped()}\";"
    FilterActionType.KEEP -> "keep;"
    FilterActionType.STOP -> "stop;"
}

private fun String.sieveEscaped(): String = replace("\\", "\\\\").replace("\"", "\\\"")

private val metadataJson = Json { explicitNulls = false }
private val HEADER_NAMES =
    mapOf(
        FilterConditionField.FROM to "From",
        FilterConditionField.TO to "To",
        FilterConditionField.CC to "Cc",
        FilterConditionField.SUBJECT to "Subject",
    )
private val TERMINAL_ACTIONS =
    setOf(FilterActionType.STOP, FilterActionType.DISCARD, FilterActionType.REJECT)
private const val METADATA_VERSION = 1
private const val METADATA_BEGIN = "/* @metadata:begin"
private const val METADATA_END = "@metadata:end */"
private const val EXTERNAL_RULES_HEADER =
    "# --- External rules (managed outside Courier) ---"
