@file:Suppress(
    "CyclomaticComplexMethod",
    "MagicNumber",
    "ReturnCount",
) // Direct RN parser port keeps fail-fast branches aligned with the oracle.

package dev.kosslan.mail.lib.sieve

internal data class ExternalParseResult(
    val rules: List<FilterRule>,
    val externalRequires: List<String>,
    val hasContent: Boolean,
)

internal fun parseExternalSieve(content: String, idPrefix: String): ExternalParseResult {
    val rules = mutableListOf<FilterRule>()
    val requires = linkedSetOf<String>()
    var index = 0
    var sawStatement = false
    scanSieveTopLevel(content).forEach { block ->
        when (block.kind) {
            SieveBlockKind.REQUIRE -> {
                sawStatement = true
                requires.addAll(extractRequireTokens(block.statement))
            }

            SieveBlockKind.IF -> {
                sawStatement = true
                rules.add(
                    parseIfRule(block, idPrefix, index)
                        ?: block.toOpaqueRule(idPrefix, index),
                )
                index++
            }

            SieveBlockKind.VACATION,
            SieveBlockKind.OTHER,
            -> {
                sawStatement = true
                rules.add(block.toOpaqueRule(idPrefix, index))
                index++
            }
        }
    }
    return ExternalParseResult(rules, requires.toList(), sawStatement)
}

private fun parseIfRule(block: SieveTopBlock, idPrefix: String, index: Int): FilterRule? {
    val afterIf = block.statement.replaceFirst(IF_PREFIX, "")
    val brace = findSieveBodyBrace(afterIf)
    val closingBrace = afterIf.lastIndex
    if (brace == -1 || closingBrace < brace || afterIf.getOrNull(closingBrace) != '}') return null
    val parsedCondition = parseCondition(afterIf.substring(0, brace).trim()) ?: return null
    if (parsedCondition.second.isEmpty()) return null
    val actions =
        splitSieveStatements(afterIf.substring(brace + 1, closingBrace).trim())
            .map { parseAction(it) ?: return null }
            .toMutableList()
    if (actions.isEmpty()) return null
    val stopProcessing =
        actions.lastOrNull()?.type == FilterActionType.STOP &&
            actions.any { it.type != FilterActionType.STOP }
    if (stopProcessing) actions.removeLast()
    val leading = block.raw.dropLast(block.statement.length)
    return FilterRule(
        id = "$idPrefix-$index",
        name = extractExternalName(leading, "Rule ${index + 1}"),
        enabled = true,
        matchType = parsedCondition.first,
        conditions = parsedCondition.second,
        actions = actions,
        stopProcessing = stopProcessing,
        origin = FilterOrigin.EXTERNAL,
        originLabel = detectOriginLabel(leading),
        rawBlock = block.raw,
    )
}

private fun parseCondition(raw: String): Pair<FilterMatchType, List<FilterCondition>>? {
    val value = raw.trim()
    if (value.isEmpty()) return null
    val all = ALLOF.matchEntire(value)
    val any = ANYOF.matchEntire(value)
    val matchType =
        when {
            any != null -> FilterMatchType.ANY
            else -> FilterMatchType.ALL
        }
    val inner = all?.groupValues?.get(1) ?: any?.groupValues?.get(1) ?: value
    val conditions = splitSieveTopLevelComma(inner).map { parseAtom(it) ?: return null }
    return matchType to conditions
}

private fun parseAtom(raw: String): FilterCondition? {
    var value = raw.trim()
    var negated = false
    if (value.startsWith("not")) {
        negated = true
        value = value.replaceFirst(NOT_PREFIX, "").trim()
        if (value.startsWith("(") && value.endsWith(")")) {
            value = value.substring(1, value.lastIndex).trim()
        }
    }
    HEADER_ATOM.matchEntire(value)?.let { match ->
        val tag = match.groupValues[1]
        val header = match.groupValues[2].sieveUnescaped()
        val rawValue = match.groupValues[3].sieveUnescaped()
        val (field, customHeader) = normalizeHeader(header)
        val (comparator, normalizedValue) =
            when {
                tag == "contains" ->
                    (if (negated) FilterComparator.NOT_CONTAINS else FilterComparator.CONTAINS) to
                        rawValue

                tag == "is" ->
                    (if (negated) FilterComparator.NOT_IS else FilterComparator.IS) to rawValue

                rawValue.count { it == '*' } == 1 && rawValue.endsWith("*") ->
                    FilterComparator.STARTS_WITH to rawValue.dropLast(1)

                rawValue.count { it == '*' } == 1 && rawValue.startsWith("*") ->
                    FilterComparator.ENDS_WITH to rawValue.drop(1)

                else -> FilterComparator.MATCHES to rawValue
            }
        return FilterCondition(field, comparator, normalizedValue, customHeader)
    }
    BODY_ATOM.matchEntire(value)?.let { match ->
        return FilterCondition(
            field = FilterConditionField.BODY,
            comparator =
                if (match.groupValues[1] == "is") {
                    FilterComparator.IS
                } else {
                    FilterComparator.CONTAINS
                },
            value = match.groupValues[2].sieveUnescaped(),
        )
    }
    SIZE_ATOM.matchEntire(value)?.let { match ->
        return FilterCondition(
            field = FilterConditionField.SIZE,
            comparator =
                if (match.groupValues[1] == "over") {
                    FilterComparator.GREATER_THAN
                } else {
                    FilterComparator.LESS_THAN
                },
            value = match.groupValues[2],
        )
    }
    return null
}

private fun parseAction(raw: String): FilterAction? {
    val value = raw.trim()
    FILEINTO_COPY.matchEntire(value)?.let {
        return FilterAction(FilterActionType.COPY, it.groupValues[1].sieveUnescaped())
    }
    FILEINTO.matchEntire(value)?.let {
        return FilterAction(FilterActionType.MOVE, it.groupValues[1].sieveUnescaped())
    }
    REDIRECT.matchEntire(value)?.let {
        return FilterAction(FilterActionType.FORWARD, it.groupValues[1].sieveUnescaped())
    }
    ADDFLAG.matchEntire(value)?.let {
        val flag = it.groupValues[1].sieveUnescaped()
        return when {
            flag == "\\Seen" -> FilterAction(FilterActionType.MARK_READ)

            flag == "\\Flagged" -> FilterAction(FilterActionType.STAR)

            flag.startsWith(LABEL_PREFIX) ->
                FilterAction(FilterActionType.ADD_LABEL, flag.removePrefix(LABEL_PREFIX))

            else -> null
        }
    }
    REJECT.matchEntire(value)?.let {
        return FilterAction(FilterActionType.REJECT, it.groupValues[1].sieveUnescaped())
    }
    return when (value) {
        "discard" -> FilterAction(FilterActionType.DISCARD)
        "keep" -> FilterAction(FilterActionType.KEEP)
        "stop" -> FilterAction(FilterActionType.STOP)
        else -> null
    }
}

private fun SieveTopBlock.toOpaqueRule(idPrefix: String, index: Int): FilterRule {
    val leading = raw.dropLast(statement.length)
    return FilterRule(
        id = "$idPrefix-$index",
        name = extractExternalName(leading, "External rule ${index + 1}"),
        enabled = true,
        matchType = FilterMatchType.ALL,
        conditions = emptyList(),
        actions = emptyList(),
        stopProcessing = false,
        origin = FilterOrigin.OPAQUE,
        originLabel = detectOriginLabel(leading),
        rawBlock = raw,
    )
}

private fun normalizeHeader(name: String): Pair<FilterConditionField, String?> =
    when (name.lowercase()) {
        "from" -> FilterConditionField.FROM to null
        "to" -> FilterConditionField.TO to null
        "cc" -> FilterConditionField.CC to null
        "subject" -> FilterConditionField.SUBJECT to null
        else -> FilterConditionField.HEADER to name
    }

private fun detectOriginLabel(leading: String): String {
    val chunk =
        leading
            .split(BLANK_LINE)
            .map(String::trim)
            .filter(String::isNotEmpty)
            .lastOrNull()
            .orEmpty()
    val lowercase = chunk.lowercase()
    return when {
        ROUNDCUBE_MARKER.containsMatchIn(chunk) ||
            "roundcube" in lowercase ||
            "managesieve" in lowercase -> "Roundcube"

        "nextcloud" in lowercase -> "Nextcloud"

        "horde" in lowercase || "ingo" in lowercase -> "Horde"

        "kolab" in lowercase -> "Kolab"

        "dovecot" in lowercase -> "Dovecot"

        "thunderbird" in lowercase -> "Thunderbird"

        else -> "External"
    }
}

private fun extractExternalName(leading: String, fallback: String): String {
    ROUNDCUBE_NAME.find(leading)?.let { return it.groupValues[1].trim() }
    RULE_NAME.find(leading)?.let { return it.groupValues[1].trim() }
    return leading
        .lineSequence()
        .map { it.replace(COMMENT_PREFIX, "").trim() }
        .filter(String::isNotEmpty)
        .lastOrNull()
        ?.takeIf { it.length <= MAX_EXTERNAL_NAME && !it.startsWith("/*") && it != "*/" }
        ?: fallback
}

private fun String.sieveUnescaped(): String = ESCAPED_CHARACTER.replace(this, "$1")

private val IF_PREFIX = Regex("""^if\s+""")
private val NOT_PREFIX = Regex("""^not\s*""")
private val ALLOF = Regex("""^allof\s*\(([\s\S]*)\)$""")
private val ANYOF = Regex("""^anyof\s*\(([\s\S]*)\)$""")
private val HEADER_ATOM =
    Regex(
        """^header\s+:(contains|is|matches)\s+"((?:[^"\\]|\\.)*)"\s+""" +
            """"((?:[^"\\]|\\.)*)"$""",
    )
private val BODY_ATOM = Regex("""^body\s+:(contains|is)\s+"((?:[^"\\]|\\.)*)"$""")
private val SIZE_ATOM = Regex("""^size\s+:(over|under)\s+(\d+)$""")
private val FILEINTO_COPY = Regex("""^fileinto\s+:copy\s+"((?:[^"\\]|\\.)*)"$""")
private val FILEINTO = Regex("""^fileinto\s+"((?:[^"\\]|\\.)*)"$""")
private val REDIRECT = Regex("""^redirect\s+"((?:[^"\\]|\\.)*)"$""")
private val ADDFLAG = Regex("""^addflag\s+"((?:[^"\\]|\\.)*)"$""")
private val REJECT = Regex("""^reject\s+"((?:[^"\\]|\\.)*)"$""")
private val BLANK_LINE = Regex("""\r?\n\s*\r?\n""")
private val ROUNDCUBE_MARKER = Regex("""rule:\s*\[""", RegexOption.IGNORE_CASE)
private val ROUNDCUBE_NAME = Regex("""#\s*rule:\s*\[([^]]+)]""", RegexOption.IGNORE_CASE)
private val RULE_NAME =
    Regex("""#\s*Rule:\s*(.+?)\s*$""", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
private val COMMENT_PREFIX = Regex("""^\s*#\s*""")
private val ESCAPED_CHARACTER = Regex("""\\(.)""")
private const val LABEL_PREFIX = "\$label:"
private const val MAX_EXTERNAL_NAME = 80
