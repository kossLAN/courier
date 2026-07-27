package dev.kosslan.mail.lib.sieve

import java.nio.charset.StandardCharsets
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

class SieveExternalRulesTest {
    @Test
    @DisplayName("parses a Roundcube-style rule with \"# rule:[Name]\" comment")
    fun parsesRoundcubeRule() {
        val script =
            "require [\"fileinto\"];\n\n" +
                "# rule:[Archive Newsletters]\n" +
                "if header :contains \"List-Id\" \"news\" {\n" +
                "    fileinto \"Newsletters\";\n" +
                "}\n"
        val rule = parseScript(script).rules.single()
        assertEquals(FilterOrigin.EXTERNAL, rule.origin)
        assertEquals("Roundcube", rule.originLabel)
        assertEquals("Archive Newsletters", rule.name)
        assertEquals(
            condition(
                FilterConditionField.HEADER,
                FilterComparator.CONTAINS,
                "news",
                "List-Id",
            ),
            rule.conditions[0],
        )
        assertEquals(action(FilterActionType.MOVE, "Newsletters"), rule.actions[0])
    }

    @Test
    @DisplayName("labels rules near a Nextcloud marker comment")
    fun labelsNextcloudRules() {
        val result =
            parseScript(
                "require [\"fileinto\"];\n\n" +
                    "# Nextcloud Mail - begin\n" +
                    "if header :contains \"Subject\" \"invoice\" {\n" +
                    "    fileinto \"Finance\";\n" +
                    "}\n# Nextcloud Mail - end\n",
            )
        assertEquals("Nextcloud", result.rules[0].originLabel)
    }

    @Test
    @DisplayName("falls back to \"External\" label when no known marker is present")
    fun usesExternalFallbackLabel() {
        val result =
            parseScript(
                "require [\"fileinto\"];\n\n" +
                    "if header :contains \"From\" \"boss@corp.com\" {\n" +
                    "    fileinto \"Important\";\n}\n",
            )
        assertEquals("External", result.rules[0].originLabel)
    }

    @Test
    @DisplayName("parses anyof/allof conditions in external rules")
    fun parsesCompoundConditions() {
        val result =
            parseScript(
                "require [\"fileinto\"];\n\n" +
                    "if anyof(header :contains \"From\" \"a@x.com\", " +
                    "header :contains \"From\" \"b@x.com\") {\n" +
                    "    fileinto \"VIP\";\n}\n",
            )
        assertEquals(FilterMatchType.ANY, result.rules[0].matchType)
        assertEquals(2, result.rules[0].conditions.size)
    }

    @Test
    @DisplayName("parses negated conditions (not header :is)")
    fun parsesNegatedConditions() {
        val rule =
            parseScript(
                "if not header :is \"From\" \"spam@x.com\" {\n    keep;\n}\n",
            ).rules[0]
        assertEquals(
            condition(
                FilterConditionField.FROM,
                FilterComparator.NOT_IS,
                "spam@x.com",
            ),
            rule.conditions[0],
        )
    }

    @Test
    @DisplayName("marks unrecognized blocks as opaque but preserves their raw text")
    fun preservesUnrecognizedBlock() {
        val result =
            parseScript(
                "require [\"relational\"];\n\n" +
                    "if header :value \"ge\" :comparator \"i;ascii-numeric\" " +
                    "\"X-Priority\" [\"3\"] {\n    keep;\n}\n",
            )
        assertFalse(result.isOpaque)
        assertEquals(FilterOrigin.OPAQUE, result.rules[0].origin)
        assertTrue("if header :value" in result.rules[0].rawBlock.orEmpty())
    }

    @Test
    @DisplayName("collects all external require tokens")
    fun collectsExternalRequires() {
        val result =
            parseScript(
                "require [\"fileinto\", \"imap4flags\", \"body\"];\n\n" +
                    "if header :is \"Subject\" \"hi\" { fileinto \"A\"; }\n",
            )
        assertTrue(
            result.externalRequires.containsAll(listOf("fileinto", "imap4flags", "body")),
        )
    }

    @Test
    @DisplayName("returns Courier rules from metadata and external rules from the rest")
    fun parsesMixedCourierAndExternalRules() {
        val mixed =
            generateScript(listOf(courierRule(name = "Courier A"))) +
                "\n# External appended by Nextcloud\n" +
                "if header :contains \"List-Id\" \"devs\" {\n    fileinto \"Dev\";\n}\n"
        val result = parseScript(mixed)
        val courier = result.rules.filter { it.origin == null || it.origin == FilterOrigin.COURIER }
        val external = result.rules.filter { it.origin == FilterOrigin.EXTERNAL }
        assertFalse(result.isOpaque)
        assertTrue(result.rules.size >= 2)
        assertEquals(1, courier.size)
        assertEquals("Courier A", courier[0].name)
        assertEquals(1, external.size)
        assertEquals("Nextcloud", external[0].originLabel)
    }

    @Test
    @DisplayName("does not return Courier-emitted if-blocks as external duplicates")
    fun avoidsCourierDuplicates() {
        val result = parseScript(generateScript(listOf(courierRule(name = "My Courier Rule"))))
        assertEquals(1, result.rules.size)
        assertEquals(null, result.rules[0].origin)
    }

    @Test
    @DisplayName("does not duplicate a Courier rule whose values contain literal braces")
    fun bracesDoNotCauseDuplicates() {
        val rule =
            courierRule(
                name = "DMARC reports",
                matchType = FilterMatchType.ANY,
                conditions =
                    listOf(
                        condition(
                            FilterConditionField.SUBJECT,
                            FilterComparator.CONTAINS,
                            "Report Domain: mydomain.com",
                        ),
                        condition(
                            FilterConditionField.SUBJECT,
                            FilterComparator.CONTAINS,
                            "Report Domain: {mydomain.com}",
                        ),
                    ),
                actions =
                    listOf(
                        action(FilterActionType.MARK_READ),
                        action(FilterActionType.MOVE, "DMARC"),
                    ),
            )
        val result = parseScript(generateScript(listOf(rule)))
        assertEquals(1, result.rules.size)
        assertEquals(null, result.rules[0].origin)
        assertEquals("DMARC reports", result.rules[0].name)
    }

    @Test
    @DisplayName("appends external rawBlocks verbatim after Courier-managed output")
    fun appendsExternalBlocks() {
        val external =
            testRule(
                id = "ext-0",
                name = "External",
                conditions =
                    listOf(
                        condition(
                            FilterConditionField.HEADER,
                            FilterComparator.CONTAINS,
                            "x",
                            "List-Id",
                        ),
                    ),
                actions = listOf(action(FilterActionType.MOVE, "Lists")),
                origin = FilterOrigin.EXTERNAL,
                originLabel = "Nextcloud",
                rawBlock =
                    "# Nextcloud Mail\n" +
                        "if header :contains \"List-Id\" \"x\" {\n" +
                        "    fileinto \"Lists\";\n}\n",
            )
        val script = generateScript(listOf(courierRule(), external))
        assertContainsAll(
            script,
            "# Rule: Courier Rule",
            "# Nextcloud Mail",
            "# --- External rules (managed outside Courier) ---",
        )
        assertTrue(
            script.indexOf("# Rule: Courier Rule") < script.indexOf("# Nextcloud Mail"),
        )
    }

    @Test
    @DisplayName("unions external requires into the top-level require line")
    fun unionsExternalRequires() {
        val requireLine =
            generateScript(
                listOf(courierRule()),
                options =
                    SieveGenerateOptions(
                        listOf("fileinto", "imap4flags", "body"),
                    ),
            ).lineSequence().first { it.startsWith("require") }
        assertContainsAll(requireLine, "\"fileinto\"", "\"imap4flags\"", "\"body\"")
    }

    @Test
    @DisplayName("strips origin/rawBlock/originLabel from Courier rules when writing metadata")
    fun stripsOriginDataFromMetadata() {
        val rule =
            courierRule(
                origin = FilterOrigin.COURIER,
                originLabel = "shouldnotbehere",
                rawBlock = "shouldnotbehere",
            )
        val serialized =
            metadata(generateScript(listOf(rule)))
                .getValue("rules")
                .jsonArray[0]
                .jsonObject
        assertFalse("origin" in serialized)
        assertFalse("originLabel" in serialized)
        assertFalse("rawBlock" in serialized)
    }

    @Test
    @DisplayName("never writes external rules into metadata")
    fun excludesExternalRulesFromMetadata() {
        val external =
            testRule(
                id = "ext-0",
                name = "Ext",
                conditions =
                    listOf(
                        condition(
                            FilterConditionField.FROM,
                            FilterComparator.IS,
                            "x@y",
                        ),
                    ),
                actions = listOf(action(FilterActionType.KEEP)),
                origin = FilterOrigin.EXTERNAL,
                rawBlock = "# ext\nif header :is \"From\" \"x@y\" { keep; }",
            )
        val rules =
            metadata(generateScript(listOf(courierRule(), external)))
                .getValue("rules")
                .jsonArray
        assertEquals(1, rules.size)
        assertEquals(
            "Courier Rule",
            rules[0].jsonObject.getValue("name").toString().trim('"'),
        )
    }

    @Test
    @DisplayName("identifies Courier, Roundcube, Nextcloud, External, and opaque rules")
    fun identifiesFixtureOrigins() {
        val result = parseScript(fixture())
        val courier =
            result.rules.filter { it.origin == null || it.origin == FilterOrigin.COURIER }
        val external = result.rules.filter { it.origin == FilterOrigin.EXTERNAL }
        val opaque = result.rules.filter { it.origin == FilterOrigin.OPAQUE }
        assertFalse(result.isOpaque)
        assertEquals(null, result.vacation)
        assertEquals(2, courier.size)
        assertTrue(external.size >= 3)
        assertEquals(1, opaque.size)
        val labels = external.map(FilterRule::originLabel)
        assertTrue("Roundcube" in labels)
        assertTrue("Nextcloud" in labels)
        assertTrue("External" in labels)
        assertTrue(":comparator \"i;ascii-numeric\"" in opaque[0].rawBlock.orEmpty())
    }

    @Test
    @DisplayName("preserves unknown-Sieve content through save round-trip")
    fun preservesUnknownFixtureContent() {
        val parsed = parseScript(fixture())
        val regenerated =
            generateScript(
                parsed.rules,
                parsed.vacation,
                SieveGenerateOptions(parsed.externalRequires),
            )
        assertContainsAll(
            regenerated,
            ":comparator \"i;ascii-numeric\"",
            "\"relational\"",
            "# Rule: Archive newsletters",
        )
    }

    @Test
    @DisplayName("preserves external rules through parse â†’ generate â†’ parse")
    fun externalRoundTrip() {
        val initial =
            "require [\"fileinto\", \"imap4flags\"];\n\n" +
                "# rule:[VIP]\nif header :contains \"From\" \"boss@company.com\" {\n" +
                "    fileinto \"VIP\";\n    addflag \"\\\\Flagged\";\n}\n\n" +
                "# Nextcloud Mail - begin\n" +
                "if header :contains \"Subject\" \"invoice\" {\n" +
                "    fileinto \"Finance\";\n}\n# Nextcloud Mail - end\n"
        val first = parseScript(initial)
        assertEquals(2, first.rules.size)
        val second =
            parseScript(
                generateScript(
                    first.rules,
                    first.vacation,
                    SieveGenerateOptions(first.externalRequires),
                ),
            )
        assertEquals(2, second.rules.size)
        assertTrue("VIP" in second.rules.map(FilterRule::name).sorted())
    }

    @Test
    @DisplayName("does not destroy external rules when Courier regenerates after an edit")
    fun editsPreserveExternalRules() {
        val initial =
            generateScript(listOf(courierRule(name = "Mine"))) +
                "\n# rule:[Untouchable]\nif header :is \"X-Spam\" \"yes\" {\n" +
                "    discard;\n}\n"
        val parsed = parseScript(initial)
        val before = parsed.rules.filter { it.origin == FilterOrigin.EXTERNAL }
        assertEquals(1, before.size)
        val edited =
            parsed.rules.map {
                if (it.origin == FilterOrigin.EXTERNAL || it.origin == FilterOrigin.OPAQUE) {
                    it
                } else {
                    it.copy(name = "Mine (edited)")
                }
            }
        val reparsed =
            parseScript(
                generateScript(
                    edited,
                    parsed.vacation,
                    SieveGenerateOptions(parsed.externalRequires),
                ),
            )
        val after = reparsed.rules.filter { it.origin == FilterOrigin.EXTERNAL }
        assertEquals(1, after.size)
        assertEquals("Untouchable", after[0].name)
        assertEquals(FilterConditionField.HEADER, after[0].conditions[0].field)
        assertEquals("X-Spam", after[0].conditions[0].headerName)
    }

    @Test
    @DisplayName(
        "collapses a Nextcloud marker-pair region into one opaque rule labeled \"Nextcloud\"",
    )
    fun collapsesNextcloudRegions() {
        val result = parseScript(nextcloudScript())
        val nextcloud = result.rules.filter { it.originLabel == "Nextcloud" }
        assertEquals(1, nextcloud.size)
        assertEquals(FilterOrigin.OPAQUE, nextcloud[0].origin)
        assertEquals(2, NEXTCLOUD_MARKER.toRegex().findAll(nextcloud[0].rawBlock.orEmpty()).count())
        assertEquals(0, result.rules.count { it.originLabel == "External" })
    }

    @Test
    @DisplayName("merges require tokens from inside Nextcloud regions into externalRequires")
    fun mergesNextcloudRequires() {
        val result = parseScript(nextcloudScript())
        assertTrue(result.externalRequires.containsAll(listOf("imap4flags", "fileinto")))
    }

    @Test
    @DisplayName("drops require-only Nextcloud regions (no separate opaque rule for them)")
    fun dropsRequireOnlyNextcloudRegion() {
        val result =
            parseScript(
                listOf(
                    NEXTCLOUD_MARKER,
                    "require [\"fileinto\"];",
                    NEXTCLOUD_MARKER,
                    "",
                ).joinToString("\n"),
            )
        assertEquals(0, result.rules.size)
        assertTrue("fileinto" in result.externalRequires)
    }

    @Test
    @DisplayName("round-trips a Nextcloud region verbatim through parse â†’ generate â†’ parse")
    fun roundTripsNextcloudRegion() {
        val initial = generateScript(listOf(courierRule(name = "Test"))) + "\n${nextcloudScript()}"
        val parsed = parseScript(initial)
        val regenerated =
            generateScript(
                parsed.rules,
                parsed.vacation,
                SieveGenerateOptions(parsed.externalRequires),
            )
        val firstMarker = regenerated.indexOf(NEXTCLOUD_MARKER)
        val lastMarker = regenerated.lastIndexOf(NEXTCLOUD_MARKER)
        assertTrue(firstMarker >= 0)
        assertTrue(lastMarker > firstMarker)
        assertContainsAll(
            regenerated,
            "# FILTER: [{\"name\":\"Wetterwarnungen\"}]",
            "# PayPal",
        )
        val reparsed = parseScript(regenerated)
        assertEquals(1, reparsed.rules.count { it.originLabel == "Nextcloud" })
        assertEquals(0, reparsed.rules.count { it.originLabel == "External" })
    }

    @Test
    @DisplayName("does not emit duplicate \"External rules\" headers across repeated saves")
    fun avoidsDuplicateExternalHeaders() {
        var script =
            generateScript(listOf(courierRule(name = "Test"))) + "\n${nextcloudScript()}"
        repeat(3) {
            val parsed = parseScript(script)
            script =
                generateScript(
                    parsed.rules,
                    parsed.vacation,
                    SieveGenerateOptions(parsed.externalRequires),
                )
        }
        assertEquals(
            1,
            Regex("# --- External rules \\(managed outside Courier\\) ---")
                .findAll(script)
                .count(),
        )
    }

    private fun fixture(): String =
        checkNotNull(javaClass.classLoader?.getResourceAsStream("fixtures/mixed-origins.sieve"))
            .readBytes()
            .toString(StandardCharsets.UTF_8)

    private fun metadata(script: String) = Json.parseToJsonElement(
        script.substringAfter("@metadata:begin\n").substringBefore("\n@metadata:end"),
    ).jsonObject

    private fun nextcloudScript(): String = listOf(
        NEXTCLOUD_MARKER,
        "require [\"imap4flags\", \"fileinto\"];",
        NEXTCLOUD_MARKER,
        "",
        NEXTCLOUD_MARKER,
        "# FILTER: [{\"name\":\"Wetterwarnungen\"}]",
        "if header :contains \"From\" \"weather@x.com\" {",
        "    fileinto \"Weather\";",
        "}",
        "",
        "# PayPal",
        "if header :contains \"From\" \"paypal.de\" {",
        "    addflag \"\$paypal\";",
        "}",
        NEXTCLOUD_MARKER,
        "",
    ).joinToString("\n")

    private fun assertContainsAll(actual: String, vararg expected: String) {
        expected.forEach { assertTrue(it in actual, "Missing <$it> in:\n$actual") }
    }
}

private fun courierRule(
    name: String = "Courier Rule",
    matchType: FilterMatchType = FilterMatchType.ALL,
    conditions: List<FilterCondition> =
        listOf(
            condition(
                FilterConditionField.FROM,
                FilterComparator.CONTAINS,
                "test@example.com",
            ),
        ),
    actions: List<FilterAction> = listOf(action(FilterActionType.MOVE, "Archive")),
    origin: FilterOrigin? = null,
    originLabel: String? = null,
    rawBlock: String? = null,
): FilterRule = testRule(
    id = "bw-1",
    name = name,
    matchType = matchType,
    conditions = conditions,
    actions = actions,
    origin = origin,
    originLabel = originLabel,
    rawBlock = rawBlock,
)

private const val NEXTCLOUD_MARKER = "### Nextcloud Mail: Filters ### DON'T EDIT ###"
