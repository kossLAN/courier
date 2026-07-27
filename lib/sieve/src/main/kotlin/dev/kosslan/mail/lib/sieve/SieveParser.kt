@file:Suppress("ReturnCount") // Fail-fast parsing prevents unsafe partial metadata recovery.

package dev.kosslan.mail.lib.sieve

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

/**
 * Parses Courier metadata and best-effort external Sieve rules.
 *
 * Content that cannot be represented by the visual editor is returned as an
 * opaque rule with its exact [FilterRule.rawBlock] so saving never rewrites it.
 */
public fun parseScript(content: String): SieveParseResult {
    val metadataStart = content.indexOf(METADATA_BEGIN)
    if (metadataStart != -1) return parseManagedScript(content, metadataStart)
    detectVacationOnlyScript(content)?.let { return it }
    return parseUnmanagedScript(content)
}

private fun parseManagedScript(content: String, metadataStart: Int): SieveParseResult {
    val metadataEnd = content.indexOf(METADATA_END, metadataStart)
    if (metadataEnd == -1) return OPAQUE_RESULT
    val metadataText =
        content
            .substring(metadataStart + METADATA_BEGIN.length, metadataEnd)
            .trim()
    val metadata =
        runCatching { metadataJson.decodeFromString<FilterMetadata>(metadataText) }
            .getOrNull()
            ?.takeIf { it.version == METADATA_VERSION }
            ?: return OPAQUE_RESULT
    val afterMetadata =
        content
            .substring(metadataEnd + METADATA_END.length)
            .replace(EXTERNAL_HEADER, "")
    val nextcloud = extractNextcloudRegions(afterMetadata)
    val external = parseExternalSieve(nextcloud.cleaned, "ext")
    val externalRequires =
        (external.externalRequires + nextcloud.requires).distinct()
    val filteredExternal =
        external.rules.filterNot { rule ->
            val raw = rule.rawBlock.orEmpty()
            val name = RULE_COMMENT.find(raw)?.groupValues?.get(1)?.trim()
            (name != null && metadata.rules.any { it.name == name }) ||
                VACATION_COMMENT.containsMatchIn(raw)
        }
    return SieveParseResult(
        rules = metadata.rules + nextcloud.rules + filteredExternal,
        isOpaque = false,
        vacation = metadata.vacation,
        externalRequires = externalRequires,
    )
}

private fun parseUnmanagedScript(content: String): SieveParseResult {
    val nextcloud = extractNextcloudRegions(content)
    val external = parseExternalSieve(nextcloud.cleaned, "ext")
    val rules = nextcloud.rules + external.rules
    val requires = (external.externalRequires + nextcloud.requires).distinct()
    if (!external.hasContent && rules.isEmpty()) {
        return SieveParseResult(
            rules = emptyList(),
            isOpaque = false,
            externalRequires = requires,
        )
    }
    if (external.rules.any { it.origin == FilterOrigin.EXTERNAL } || rules.isNotEmpty()) {
        return SieveParseResult(
            rules = rules,
            isOpaque = false,
            externalRequires = requires,
        )
    }
    return OPAQUE_RESULT
}

/**
 * Detects Stalwart-generated vacation-only scripts without Courier metadata.
 *
 * Stalwart v0.16.7 may synthesize this script around VacationResponse/set.
 * Treating it as opaque would make the standard vacation settings read-only.
 */
private fun detectVacationOnlyScript(content: String): SieveParseResult? {
    if (!VACATION_WORD.containsMatchIn(content)) return null
    val stripped =
        content
            .replace(REQUIRE_DIRECTIVE, "")
            .replace(HASH_COMMENT, "")
            .replace(BLOCK_COMMENT, "")
            .trim()
    val structure = stripped.replace(QUOTED_SIEVE_STRING, "\"\"")
    if (CONDITIONAL_WORD.containsMatchIn(structure)) return null
    if (!VACATION_WORD.containsMatchIn(structure)) return null
    val subject =
        SUBJECT.find(stripped)
            ?.groupValues
            ?.get(1)
            ?.sieveUnescaped()
            .orEmpty()
    val mimeBody = MIME_BODY.find(stripped)?.groupValues?.get(1)?.trim()
    val textBody =
        mimeBody
            ?: QUOTED_CAPTURE
                .findAll(stripped)
                .lastOrNull()
                ?.groupValues
                ?.get(1)
                ?.sieveUnescaped()
                .orEmpty()
    return SieveParseResult(
        rules = emptyList(),
        isOpaque = false,
        vacation =
            VacationSieveConfig(
                isEnabled = true,
                subject = subject,
                textBody = textBody,
            ),
    )
}

private fun String.sieveUnescaped(): String = ESCAPED_CHARACTER.replace(this, "$1")

private val metadataJson =
    Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }
private val OPAQUE_RESULT = SieveParseResult(emptyList(), isOpaque = true)
private val EXTERNAL_HEADER =
    Regex(
        """^[ \t]*#[ \t]*---[ \t]*External rules """ +
            """\(managed outside Courier\)[ \t]*---[ \t]*\r?\n""",
        RegexOption.MULTILINE,
    )
private val RULE_COMMENT = Regex("""#\s*Rule:\s*(.+?)\s*$""", RegexOption.MULTILINE)
private val VACATION_COMMENT = Regex("""#\s*Vacation auto-reply""", RegexOption.IGNORE_CASE)
private val VACATION_WORD = Regex("""\bvacation\b""")
private val CONDITIONAL_WORD = Regex("""\b(?:if|elsif|else)\b""")
private val REQUIRE_DIRECTIVE = Regex("""^\s*require\s+\[[^]]*]\s*;""", RegexOption.MULTILINE)
private val HASH_COMMENT = Regex("""#[^\n]*""")
private val BLOCK_COMMENT = Regex("""/\*[\s\S]*?\*/""")
private val QUOTED_SIEVE_STRING = Regex(""""(?:[^"\\]|\\.)*"""")
private val QUOTED_CAPTURE = Regex(""""((?:[^"\\]|\\.)*)"""")
private val SUBJECT = Regex(""":subject\s+"((?:[^"\\]|\\.)*)"""")
private val MIME_BODY =
    Regex("""Content-Transfer-Encoding:[^\r\n]*\r?\n\r?\n([\s\S]*?)"[\s\S]*?;""")
private val ESCAPED_CHARACTER = Regex("""\\(.)""")
private const val METADATA_VERSION = 1
private const val METADATA_BEGIN = "/* @metadata:begin"
private const val METADATA_END = "@metadata:end */"
