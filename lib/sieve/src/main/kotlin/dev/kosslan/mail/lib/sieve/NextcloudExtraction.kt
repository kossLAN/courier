package dev.kosslan.mail.lib.sieve

internal data class NextcloudExtraction(
    val cleaned: String,
    val rules: List<FilterRule>,
    val requires: List<String>,
)

/**
 * Preserves Nextcloud marker-pair regions as one opaque block.
 *
 * Nextcloud wraps its managed Sieve in paired marker lines. Parsing the inner
 * statements separately drops those ownership markers and makes later saves
 * rewrite content that Bulwark does not own.
 */
internal fun extractNextcloudRegions(content: String): NextcloudExtraction {
    val positions = mutableListOf<Int>()
    var searchFrom = 0
    while (true) {
        val position = content.indexOf(NEXTCLOUD_BLOCK_MARKER, searchFrom)
        if (position == -1) break
        if (position == 0 || content[position - 1] == '\n') positions.add(position)
        searchFrom = position + NEXTCLOUD_BLOCK_MARKER.length
    }
    if (positions.size < 2) return NextcloudExtraction(content, emptyList(), emptyList())

    val rules = mutableListOf<FilterRule>()
    val requires = linkedSetOf<String>()
    val cleaned = StringBuilder()
    var cursor = 0
    var pair = 0
    while (pair + 1 < positions.size) {
        val start = positions[pair]
        val close = positions[pair + 1]
        val lineEnd = content.indexOf('\n', close + NEXTCLOUD_BLOCK_MARKER.length)
        val end = if (lineEnd == -1) content.length else lineEnd + 1
        cleaned.append(content.substring(cursor, start))
        val raw = content.substring(start, end)
        REQUIRE_LIST.findAll(raw).forEach { match ->
            QUOTED.findAll(match.groupValues[1]).forEach {
                requires.add(it.groupValues[1])
            }
        }
        REQUIRE_SINGLE.find(raw)?.let { requires.add(it.groupValues[1]) }
        val meaningful =
            raw
                .replace(NEXTCLOUD_BLOCK_MARKER, "")
                .replace(REQUIRE_LIST, "")
                .replace(REQUIRE_SINGLE, "")
                .replace(QUOTED_SIEVE_STRING, "\"\"")
                .replace(HASH_COMMENT, "")
                .replace(BLOCK_COMMENT, "")
                .trim()
        if (meaningful.isNotEmpty()) {
            rules.add(
                FilterRule(
                    id = "nextcloud-${rules.size}",
                    name = "Nextcloud Mail filters",
                    enabled = true,
                    matchType = FilterMatchType.ALL,
                    conditions = emptyList(),
                    actions = emptyList(),
                    stopProcessing = false,
                    origin = FilterOrigin.OPAQUE,
                    originLabel = "Nextcloud",
                    rawBlock = raw,
                ),
            )
        }
        cursor = end
        pair += 2
    }
    cleaned.append(content.substring(cursor))
    return NextcloudExtraction(cleaned.toString(), rules, requires.toList())
}

internal const val NEXTCLOUD_BLOCK_MARKER =
    "### Nextcloud Mail: Filters ### DON'T EDIT ###"

private val REQUIRE_LIST = Regex("""require\s+\[([\s\S]*?)]\s*;""")
private val REQUIRE_SINGLE = Regex("""require\s+"([^"]+)"\s*;""")
private val QUOTED = Regex(""""([^"]+)"""")
private val QUOTED_SIEVE_STRING = Regex(""""(?:[^"\\]|\\.)*"""")
private val HASH_COMMENT = Regex("""#[^\n]*""")
private val BLOCK_COMMENT = Regex("""/\*[\s\S]*?\*/""")
