@file:Suppress(
    "CyclomaticComplexMethod",
    "LoopWithTooManyJumpStatements",
    "TooManyFunctions",
) // Character scanner branches preserve quoted/commented Sieve byte boundaries.

package dev.kosslan.mail.lib.sieve

internal enum class SieveBlockKind {
    REQUIRE,
    IF,
    VACATION,
    OTHER,
}

internal data class SieveTopBlock(val kind: SieveBlockKind, val raw: String, val statement: String)

internal fun scanSieveTopLevel(content: String): List<SieveTopBlock> {
    val blocks = mutableListOf<SieveTopBlock>()
    var cursor = 0
    var segmentStart = 0
    while (cursor < content.length) {
        while (cursor < content.length && content[cursor].isWhitespace()) cursor++
        if (cursor >= content.length) break
        when {
            content[cursor] == '#' -> {
                cursor = content.skipHashComment(cursor)
                continue
            }

            content.startsWith("/*", cursor) -> {
                cursor = content.skipBlockComment(cursor)
                continue
            }
        }
        val identifier = IDENTIFIER.matchAt(content, cursor)?.value
        if (identifier == null) {
            cursor++
            continue
        }
        val statementStart = cursor
        cursor += identifier.length
        val kind =
            when (identifier) {
                "require" -> SieveBlockKind.REQUIRE
                "if" -> SieveBlockKind.IF
                "vacation" -> SieveBlockKind.VACATION
                else -> SieveBlockKind.OTHER
            }
        cursor =
            if (kind == SieveBlockKind.IF) {
                content.skipIfStatement(cursor)
            } else {
                content.skipStatement(cursor)
            }
        blocks.add(
            SieveTopBlock(
                kind = kind,
                raw = content.substring(segmentStart, cursor),
                statement = content.substring(statementStart, cursor),
            ),
        )
        segmentStart = cursor
    }
    return blocks
}

internal fun extractRequireTokens(statement: String): List<String> {
    val list = REQUIRE_LIST.find(statement)
    if (list != null) return QUOTED.findAll(list.groupValues[1]).map { it.groupValues[1] }.toList()
    return REQUIRE_SINGLE.find(statement)?.let { listOf(it.groupValues[1]) }.orEmpty()
}

internal fun splitSieveTopLevelComma(value: String): List<String> {
    val parts = mutableListOf<String>()
    var depth = 0
    var start = 0
    var cursor = 0
    while (cursor < value.length) {
        when (value[cursor]) {
            '"' -> {
                cursor = value.skipStringLiteral(cursor)
                continue
            }

            '(', '[', '{' -> depth++

            ')', ']', '}' -> depth--

            ',' ->
                if (depth == 0) {
                    parts.add(value.substring(start, cursor))
                    start = cursor + 1
                }
        }
        cursor++
    }
    parts.add(value.substring(start))
    return parts.map(String::trim).filter(String::isNotEmpty)
}

internal fun splitSieveStatements(body: String): List<String> {
    val statements = mutableListOf<String>()
    var start = 0
    var cursor = 0
    while (cursor < body.length) {
        when {
            body[cursor] == '"' -> {
                cursor = body.skipStringLiteral(cursor)
                continue
            }

            body[cursor] == '#' -> {
                cursor = body.skipHashComment(cursor)
                continue
            }

            body.startsWith("/*", cursor) -> {
                cursor = body.skipBlockComment(cursor)
                continue
            }

            body[cursor] == ';' -> {
                statements.add(body.substring(start, cursor))
                start = cursor + 1
            }
        }
        cursor++
    }
    body.substring(start).trim().takeIf(String::isNotEmpty)?.let(statements::add)
    return statements.map(String::trim).filter(String::isNotEmpty)
}

internal fun findSieveBodyBrace(value: String): Int {
    var cursor = 0
    while (cursor < value.length) {
        when {
            value[cursor] == '"' -> {
                cursor = value.skipStringLiteral(cursor)
                continue
            }

            value[cursor] == '#' -> {
                cursor = value.skipHashComment(cursor)
                continue
            }

            value.startsWith("/*", cursor) -> {
                cursor = value.skipBlockComment(cursor)
                continue
            }

            value[cursor] == '{' -> return cursor
        }
        cursor++
    }
    return -1
}

private fun String.skipStringLiteral(start: Int): Int {
    var cursor = start + 1
    while (cursor < length) {
        when (this[cursor]) {
            '\\' -> cursor += 2
            '"' -> return cursor + 1
            else -> cursor++
        }
    }
    return cursor
}

private fun String.skipHashComment(start: Int): Int {
    var cursor = start
    while (cursor < length && this[cursor] != '\n') cursor++
    return cursor
}

private fun String.skipBlockComment(start: Int): Int {
    val end = indexOf("*/", start + 2)
    return if (end == -1) length else end + 2
}

private fun String.skipStatement(start: Int): Int {
    var cursor = start
    while (cursor < length) {
        when {
            this[cursor] == '"' -> {
                cursor = skipStringLiteral(cursor)
                continue
            }

            this[cursor] == '#' -> {
                cursor = skipHashComment(cursor)
                continue
            }

            startsWith("/*", cursor) -> {
                cursor = skipBlockComment(cursor)
                continue
            }

            this[cursor] == ';' -> return cursor + 1
        }
        cursor++
    }
    return cursor
}

private fun String.skipIfStatement(start: Int): Int {
    var cursor = start
    while (cursor < length && this[cursor] != '{') {
        when {
            this[cursor] == '"' -> {
                cursor = skipStringLiteral(cursor)
                continue
            }

            this[cursor] == '(' -> {
                cursor = skipBalanced(cursor, '(', ')')
                continue
            }

            this[cursor] == '#' -> {
                cursor = skipHashComment(cursor)
                continue
            }

            startsWith("/*", cursor) -> {
                cursor = skipBlockComment(cursor)
                continue
            }
        }
        cursor++
    }
    return if (cursor >= length) cursor else skipBalanced(cursor, '{', '}')
}

private fun String.skipBalanced(start: Int, open: Char, close: Char): Int {
    var cursor = start
    var depth = 0
    while (cursor < length) {
        when {
            this[cursor] == '"' -> {
                cursor = skipStringLiteral(cursor)
                continue
            }

            this[cursor] == '#' -> {
                cursor = skipHashComment(cursor)
                continue
            }

            startsWith("/*", cursor) -> {
                cursor = skipBlockComment(cursor)
                continue
            }

            this[cursor] == open -> depth++

            this[cursor] == close -> {
                depth--
                if (depth == 0) return cursor + 1
            }
        }
        cursor++
    }
    return cursor
}

private val IDENTIFIER = Regex("[a-zA-Z_][a-zA-Z0-9_]*")
private val REQUIRE_LIST = Regex("""require\s+\[([\s\S]*?)]\s*;""")
private val REQUIRE_SINGLE = Regex("""require\s+"([^"]+)"\s*;""")
private val QUOTED = Regex(""""([^"]+)"""")
