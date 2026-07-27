package dev.kosslan.mail.lib.sieve

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

class SieveParserTest {
    @Test
    @DisplayName("extracts rules from valid metadata")
    fun extractsRulesFromValidMetadata() {
        val rules = listOf(testRule())
        val result = parseScript(generateScript(rules))
        assertFalse(result.isOpaque)
        assertEquals(rules, result.rules)
    }

    @Test
    @DisplayName("parses external rules when no Bulwark metadata is present")
    fun parsesExternalRulesWithoutMetadata() {
        val result =
            parseScript(
                "require [\"fileinto\"];\n" +
                    "if header :contains \"From\" \"x\" { fileinto \"Y\"; }",
            )
        assertFalse(result.isOpaque)
        assertEquals(1, result.rules.size)
        assertEquals(FilterOrigin.EXTERNAL, result.rules[0].origin)
        assertEquals(
            condition(FilterConditionField.FROM, FilterComparator.CONTAINS, "x"),
            result.rules[0].conditions[0],
        )
        assertEquals(action(FilterActionType.MOVE, "Y"), result.rules[0].actions[0])
        assertTrue("fileinto" in result.externalRequires)
    }

    @Test
    @DisplayName("returns isOpaque for corrupted JSON")
    fun returnsOpaqueForCorruptedJson() {
        assertOpaque("/* @metadata:begin\n{not valid json\n@metadata:end */")
    }

    @Test
    @DisplayName("returns isOpaque for version mismatch")
    fun returnsOpaqueForVersionMismatch() {
        assertOpaque("/* @metadata:begin\n{\"version\":2,\"rules\":[]}\n@metadata:end */")
    }

    @Test
    @DisplayName("returns isOpaque for empty metadata block")
    fun returnsOpaqueForEmptyMetadata() {
        assertOpaque("/* @metadata:begin\n\n@metadata:end */")
    }

    @Test
    @DisplayName("returns isOpaque for missing rules array")
    fun returnsOpaqueForMissingRules() {
        assertOpaque("/* @metadata:begin\n{\"version\":1}\n@metadata:end */")
    }

    @Test
    @DisplayName("returns isOpaque for invalid rule objects")
    fun returnsOpaqueForInvalidRules() {
        assertOpaque(
            "/* @metadata:begin\n{\"version\":1,\"rules\":[{\"id\":\"x\"}]}\n" +
                "@metadata:end */",
        )
    }

    @Test
    @DisplayName("handles metadata with extra whitespace")
    fun handlesMetadataWhitespace() {
        val ruleJson = metadataJson()
        val result =
            parseScript(
                "/* @metadata:begin\n   $ruleJson   \n@metadata:end */\n\n" +
                    "require [\"fileinto\"];",
            )
        assertFalse(result.isOpaque)
        assertEquals(listOf(testRule()), result.rules)
    }

    @Test
    @DisplayName("handles script with only metadata block")
    fun handlesOnlyMetadata() {
        val rules = listOf(testRule(enabled = false))
        val script = metadataOnly(generateScript(rules))
        val result = parseScript(script)
        assertFalse(result.isOpaque)
        assertEquals(rules, result.rules)
    }

    @Test
    @DisplayName("returns isOpaque for missing end marker")
    fun returnsOpaqueForMissingEndMarker() {
        assertTrue(parseScript("/* @metadata:begin\n{\"version\":1,\"rules\":[]}").isOpaque)
    }

    @Test
    @DisplayName("treats an empty string as an empty, editable script (not opaque)")
    fun emptyStringIsEditable() {
        val result = parseScript("")
        assertFalse(result.isOpaque)
        assertEquals(emptyList<FilterRule>(), result.rules)
    }

    @Test
    @DisplayName("preserves complex rules through generate â†’ parse")
    fun preservesComplexRules() {
        val rules =
            listOf(
                testRule(id = "1", name = "Newsletter", stopProcessing = true),
                testRule(
                    id = "2",
                    name = "VIP",
                    matchType = FilterMatchType.ANY,
                    conditions =
                        listOf(
                            condition(
                                FilterConditionField.FROM,
                                FilterComparator.IS,
                                "boss@company.com",
                            ),
                            condition(
                                FilterConditionField.FROM,
                                FilterComparator.IS,
                                "ceo@company.com",
                            ),
                        ),
                    actions =
                        listOf(
                            action(FilterActionType.STAR),
                            action(FilterActionType.MARK_READ),
                        ),
                ),
                testRule(id = "3", name = "Disabled", enabled = false),
            )
        val result = parseScript(generateScript(rules))
        assertFalse(result.isOpaque)
        assertEquals(rules, result.rules)
    }

    @Test
    @DisplayName("preserves rules with special characters")
    fun preservesSpecialCharacters() {
        val rules =
            listOf(
                testRule(
                    conditions =
                        listOf(
                            condition(
                                FilterConditionField.SUBJECT,
                                FilterComparator.CONTAINS,
                                "say \"hello\" \\ world",
                            ),
                        ),
                    actions = listOf(action(FilterActionType.MOVE, "My \"Folder\"")),
                ),
            )
        assertEquals(rules, parseScript(generateScript(rules)).rules)
    }

    @Test
    @DisplayName("preserves all action types")
    fun preservesAllActionTypes() {
        val rules =
            listOf(
                testRule(
                    actions =
                        listOf(
                            action(FilterActionType.MOVE, "Folder"),
                            action(FilterActionType.COPY, "Backup"),
                            action(FilterActionType.FORWARD, "fwd@x.com"),
                            action(FilterActionType.MARK_READ),
                            action(FilterActionType.STAR),
                            action(FilterActionType.ADD_LABEL, "Tag"),
                            action(FilterActionType.KEEP),
                        ),
                ),
            )
        assertEquals(rules, parseScript(generateScript(rules)).rules)
    }

    @Test
    @DisplayName("returns isOpaque when rule has non-string id")
    fun returnsOpaqueForNonStringId() {
        assertOpaque(metadataWithRule("\"id\":123"))
    }

    @Test
    @DisplayName("returns isOpaque when rule has non-boolean enabled")
    fun returnsOpaqueForNonBooleanEnabled() {
        assertOpaque(metadataWithRule("\"id\":\"1\",\"enabled\":\"yes\""))
    }

    @Test
    @DisplayName("returns isOpaque when rule has invalid matchType")
    fun returnsOpaqueForInvalidMatchType() {
        assertOpaque(
            metadataWithRule(
                "\"id\":\"1\",\"enabled\":true,\"matchType\":\"none\"",
                includeMatchType = false,
            ),
        )
    }

    @Test
    @DisplayName("returns isOpaque when condition missing value")
    fun returnsOpaqueForConditionWithoutValue() {
        assertOpaque(
            metadataWithRule(
                "\"id\":\"1\",\"enabled\":true,\"conditions\":" +
                    "[{\"field\":\"from\",\"comparator\":\"contains\"}]",
                includeConditions = false,
            ),
        )
    }

    @Test
    @DisplayName("returns isOpaque when action missing type")
    fun returnsOpaqueForActionWithoutType() {
        assertOpaque(
            metadataWithRule(
                "\"id\":\"1\",\"enabled\":true,\"actions\":[{\"value\":\"Inbox\"}]",
                includeActions = false,
            ),
        )
    }

    @Test
    @DisplayName("accepts valid empty rules array")
    fun acceptsEmptyRulesArray() {
        val result =
            parseScript("/* @metadata:begin\n{\"version\":1,\"rules\":[]}\n@metadata:end */")
        assertFalse(result.isOpaque)
        assertEquals(emptyList<FilterRule>(), result.rules)
    }

    @Test
    @DisplayName("preserves all comparator types through round-trip")
    fun preservesAllComparators() {
        val comparators =
            listOf(
                FilterComparator.CONTAINS,
                FilterComparator.NOT_CONTAINS,
                FilterComparator.IS,
                FilterComparator.NOT_IS,
                FilterComparator.STARTS_WITH,
                FilterComparator.ENDS_WITH,
                FilterComparator.MATCHES,
            )
        val rules =
            comparators.mapIndexed { index, comparator ->
                testRule(
                    id = "r$index",
                    name = "Rule ${comparator.name.lowercase()}",
                    conditions =
                        listOf(condition(FilterConditionField.FROM, comparator, "test")),
                )
            }
        assertEquals(rules, parseScript(generateScript(rules)).rules)
    }

    @Test
    @DisplayName("preserves size comparators through round-trip")
    fun preservesSizeComparators() {
        val rules =
            listOf(
                testRule(
                    id = "r1",
                    conditions =
                        listOf(
                            condition(
                                FilterConditionField.SIZE,
                                FilterComparator.GREATER_THAN,
                                "1000",
                            ),
                        ),
                    actions = listOf(action(FilterActionType.DISCARD)),
                ),
                testRule(
                    id = "r2",
                    conditions =
                        listOf(
                            condition(
                                FilterConditionField.SIZE,
                                FilterComparator.LESS_THAN,
                                "500",
                            ),
                        ),
                    actions = listOf(action(FilterActionType.KEEP)),
                ),
            )
        assertEquals(rules, parseScript(generateScript(rules)).rules)
    }

    @Test
    @DisplayName("preserves header field with custom headerName")
    fun preservesCustomHeaderName() {
        val rules =
            listOf(
                testRule(
                    conditions =
                        listOf(
                            condition(
                                FilterConditionField.HEADER,
                                FilterComparator.CONTAINS,
                                "test",
                                "X-My-Header",
                            ),
                        ),
                ),
            )
        assertEquals(rules, parseScript(generateScript(rules)).rules)
    }

    private fun assertOpaque(script: String) {
        val result = parseScript(script)
        assertTrue(result.isOpaque)
        assertEquals(emptyList<FilterRule>(), result.rules)
    }

    private fun metadataJson(): String = metadataOnly(generateScript(listOf(testRule())))
        .substringAfter("/* @metadata:begin\n")
        .substringBefore("\n@metadata:end */")

    private fun metadataOnly(script: String): String =
        script.substringBefore("@metadata:end */") + "@metadata:end */"

    private fun metadataWithRule(
        prefix: String,
        includeMatchType: Boolean = true,
        includeConditions: Boolean = true,
        includeActions: Boolean = true,
    ): String {
        val fields =
            buildList {
                add(prefix)
                add("\"name\":\"x\"")
                if ("\"enabled\":" !in prefix) add("\"enabled\":true")
                if (includeMatchType) add("\"matchType\":\"all\"")
                if (includeConditions) {
                    add(
                        "\"conditions\":[{\"field\":\"from\"," +
                            "\"comparator\":\"contains\",\"value\":\"a\"}]",
                    )
                }
                if (includeActions) add("\"actions\":[{\"type\":\"keep\"}]")
                add("\"stopProcessing\":false")
            }.joinToString(",")
        return "/* @metadata:begin\n{\"version\":1,\"rules\":[{$fields}]}\n@metadata:end */"
    }
}
