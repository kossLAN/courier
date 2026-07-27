package dev.kosslan.mail.lib.sieve

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory

@Suppress("LargeClass") // Holds the complete 57-case RN generator oracle in one suite.
class SieveGeneratorTest {
    @Test
    @DisplayName("outputs metadata and no require for empty rules")
    fun `outputs metadata and no require for empty rules`() {
        val script = generateScript(emptyList())
        assertTrue("/* @metadata:begin" in script)
        assertTrue("@metadata:end */" in script)
        assertFalse("require" in script)
    }

    @Test
    @DisplayName("embeds compact metadata JSON")
    fun `embeds compact metadata JSON`() {
        val metadata = metadata(generateScript(listOf(testRule())))
        assertEquals(1, metadata.getValue("version").jsonPrimitive.content.toInt())
        assertEquals(1, metadata.getValue("rules").jsonArray.size)
        assertEquals(
            "rule-1",
            metadata
                .getValue("rules")
                .jsonArray[0]
                .jsonObject
                .getValue("id")
                .jsonPrimitive
                .content,
        )
    }

    @Test
    @DisplayName("generates single rule with from/contains")
    fun `generates single rule with from_contains`() {
        val script = generateScript(listOf(testRule()))
        assertContainsAll(
            script,
            "# Rule: Test Rule",
            "if header :contains \"From\" \"test@example.com\"",
            "fileinto \"Archive\";",
        )
    }

    @TestFactory
    fun conditionFields(): List<DynamicTest> = listOf(
        ConditionCase(
            "maps to field to \"To\" header",
            condition(FilterConditionField.TO, FilterComparator.CONTAINS, "me@x.com"),
            "header :contains \"To\" \"me@x.com\"",
        ),
        ConditionCase(
            "maps cc field to \"Cc\" header",
            condition(FilterConditionField.CC, FilterComparator.IS, "cc@x.com"),
            "header :is \"Cc\" \"cc@x.com\"",
        ),
        ConditionCase(
            "maps subject field to \"Subject\" header",
            condition(FilterConditionField.SUBJECT, FilterComparator.CONTAINS, "hello"),
            "header :contains \"Subject\" \"hello\"",
        ),
        ConditionCase(
            "maps header field with custom headerName",
            condition(
                FilterConditionField.HEADER,
                FilterComparator.CONTAINS,
                "test",
                "X-Custom",
            ),
            "header :contains \"X-Custom\" \"test\"",
        ),
        ConditionCase(
            "handles size greater_than",
            condition(FilterConditionField.SIZE, FilterComparator.GREATER_THAN, "1000000"),
            "size :over 1000000",
        ),
        ConditionCase(
            "handles size less_than",
            condition(FilterConditionField.SIZE, FilterComparator.LESS_THAN, "500"),
            "size :under 500",
        ),
        ConditionCase(
            "handles body contains",
            condition(FilterConditionField.BODY, FilterComparator.CONTAINS, "keyword"),
            "body :contains \"keyword\"",
            extra = "\"body\"",
        ),
        ConditionCase(
            "handles body is",
            condition(FilterConditionField.BODY, FilterComparator.IS, "exact"),
            "body :is \"exact\"",
        ),
    ).map { case ->
        DynamicTest.dynamicTest(case.name) {
            val script =
                generateScript(listOf(testRule(conditions = listOf(case.condition))))
            assertTrue(case.expected in script)
            case.extra?.let { assertTrue(it in script) }
        }
    }

    @TestFactory
    fun comparators(): List<DynamicTest> = listOf(
        ConditionCase(
            "generates not_contains with not wrapper",
            condition(FilterConditionField.FROM, FilterComparator.NOT_CONTAINS, "spam"),
            "not header :contains \"From\" \"spam\"",
        ),
        ConditionCase(
            "generates not_is with not wrapper",
            condition(FilterConditionField.FROM, FilterComparator.NOT_IS, "bad@x.com"),
            "not header :is \"From\" \"bad@x.com\"",
        ),
        ConditionCase(
            "generates starts_with as :matches with trailing *",
            condition(FilterConditionField.SUBJECT, FilterComparator.STARTS_WITH, "Re:"),
            "header :matches \"Subject\" \"Re:*\"",
        ),
        ConditionCase(
            "generates ends_with as :matches with leading *",
            condition(FilterConditionField.SUBJECT, FilterComparator.ENDS_WITH, "urgent"),
            "header :matches \"Subject\" \"*urgent\"",
        ),
        ConditionCase(
            "generates matches as :matches",
            condition(FilterConditionField.FROM, FilterComparator.MATCHES, "*@company.com"),
            "header :matches \"From\" \"*@company.com\"",
        ),
    ).map { case ->
        DynamicTest.dynamicTest(case.name) {
            val script =
                generateScript(listOf(testRule(conditions = listOf(case.condition))))
            assertTrue(case.expected in script)
        }
    }

    @Test
    @DisplayName("wraps multiple conditions with allof for matchType all")
    fun `wraps multiple conditions with allof for matchType all`() {
        val script =
            generateScript(
                listOf(
                    testRule(
                        matchType = FilterMatchType.ALL,
                        conditions =
                            listOf(
                                condition(
                                    FilterConditionField.FROM,
                                    FilterComparator.CONTAINS,
                                    "a",
                                ),
                                condition(
                                    FilterConditionField.SUBJECT,
                                    FilterComparator.CONTAINS,
                                    "b",
                                ),
                            ),
                    ),
                ),
            )
        assertTrue(
            "allof(header :contains \"From\" \"a\", " +
                "header :contains \"Subject\" \"b\")" in script,
        )
    }

    @Test
    @DisplayName("wraps multiple conditions with anyof for matchType any")
    fun `wraps multiple conditions with anyof for matchType any`() {
        val script =
            generateScript(
                listOf(
                    testRule(
                        matchType = FilterMatchType.ANY,
                        conditions =
                            listOf(
                                condition(
                                    FilterConditionField.FROM,
                                    FilterComparator.CONTAINS,
                                    "x",
                                ),
                                condition(
                                    FilterConditionField.TO,
                                    FilterComparator.CONTAINS,
                                    "y",
                                ),
                            ),
                    ),
                ),
            )
        assertTrue(
            "anyof(header :contains \"From\" \"x\", header :contains \"To\" \"y\")" in script,
        )
    }

    @Test
    @DisplayName("uses no wrapper for single condition")
    fun `uses no wrapper for single condition`() {
        val script = generateScript(listOf(testRule()))
        assertFalse("allof" in script)
        assertFalse("anyof" in script)
    }

    @TestFactory
    fun actions(): List<DynamicTest> = listOf(
        ActionCase(
            "generates move as fileinto",
            action(FilterActionType.MOVE, "Spam"),
            "fileinto \"Spam\";",
        ),
        ActionCase(
            "generates copy as fileinto :copy",
            action(FilterActionType.COPY, "Backup"),
            "fileinto :copy \"Backup\";",
        ),
        ActionCase(
            "generates forward as redirect",
            action(FilterActionType.FORWARD, "fwd@x.com"),
            "redirect \"fwd@x.com\";",
        ),
        ActionCase(
            "generates mark_read as addflag \\Seen",
            action(FilterActionType.MARK_READ),
            "addflag \"\\\\Seen\";",
        ),
        ActionCase(
            "generates star as addflag \\Flagged",
            action(FilterActionType.STAR),
            "addflag \"\\\\Flagged\";",
        ),
        ActionCase(
            "generates add_label as addflag \$label:Label",
            action(FilterActionType.ADD_LABEL, "Important"),
            "addflag \"\$label:Important\";",
        ),
        ActionCase("generates discard", action(FilterActionType.DISCARD), "discard;"),
        ActionCase(
            "generates reject with message",
            action(FilterActionType.REJECT, "Go away"),
            "reject \"Go away\";",
        ),
        ActionCase("generates keep", action(FilterActionType.KEEP), "keep;"),
        ActionCase("generates stop", action(FilterActionType.STOP), "stop;"),
    ).map { case ->
        DynamicTest.dynamicTest(case.name) {
            val script = generateScript(listOf(testRule(actions = listOf(case.action))))
            assertTrue(case.expected in script)
        }
    }

    @Test
    @DisplayName("appends stop when stopProcessing is true")
    fun `appends stop when stopProcessing is true`() {
        val script = generateScript(listOf(testRule(stopProcessing = true)))
        assertTrue("stop;" in script.substring(script.indexOf("if ")))
    }

    @Test
    @DisplayName("does not duplicate stop if last action is stop")
    fun `does not duplicate stop if last action is stop`() {
        val script =
            generateScript(
                listOf(
                    testRule(
                        actions =
                            listOf(
                                action(FilterActionType.MOVE, "X"),
                                action(FilterActionType.STOP),
                            ),
                        stopProcessing = true,
                    ),
                ),
            )
        assertEquals(1, "stop;".toRegex().findAll(script).count())
    }

    @TestFactory
    fun terminalActionsDoNotAppendStop(): List<DynamicTest> = listOf(
        "does not append stop after discard" to action(FilterActionType.DISCARD),
        "does not append stop after reject" to action(FilterActionType.REJECT, "No"),
    ).map { (name, terminal) ->
        DynamicTest.dynamicTest(name) {
            val script =
                generateScript(
                    listOf(testRule(actions = listOf(terminal), stopProcessing = true)),
                )
            assertFalse("stop;" in script)
        }
    }

    @Test
    @DisplayName("excludes disabled rules from Sieve code")
    fun `excludes disabled rules from Sieve code`() {
        val script = generateScript(listOf(testRule(enabled = false, name = "Hidden")))
        assertFalse("# Rule: Hidden" in script)
        assertFalse("if header" in script)
    }

    @Test
    @DisplayName("preserves disabled rules in metadata")
    fun `preserves disabled rules in metadata`() {
        val rule =
            metadata(generateScript(listOf(testRule(enabled = false))))
                .getValue("rules")
                .jsonArray[0]
                .jsonObject
        assertFalse(rule.getValue("enabled").jsonPrimitive.content.toBoolean())
    }

    @Test
    @DisplayName("handles mixed enabled and disabled rules")
    fun `handles mixed enabled and disabled rules`() {
        val script =
            generateScript(
                listOf(
                    testRule(id = "1", name = "Active"),
                    testRule(id = "2", name = "Inactive", enabled = false),
                    testRule(id = "3", name = "Also Active"),
                ),
            )
        assertTrue("# Rule: Active" in script)
        assertFalse("# Rule: Inactive" in script)
        assertTrue("# Rule: Also Active" in script)
    }

    @TestFactory
    fun requireExtensions(): List<DynamicTest> = listOf(
        RequireCase(
            "includes fileinto for move",
            testRule(actions = listOf(action(FilterActionType.MOVE, "X"))),
            listOf("\"fileinto\""),
        ),
        RequireCase(
            "includes fileinto and copy for copy action",
            testRule(actions = listOf(action(FilterActionType.COPY, "X"))),
            listOf("\"copy\"", "\"fileinto\""),
        ),
        RequireCase(
            "includes imap4flags for mark_read",
            testRule(actions = listOf(action(FilterActionType.MARK_READ))),
            listOf("\"imap4flags\""),
        ),
        RequireCase(
            "includes imap4flags for star",
            testRule(actions = listOf(action(FilterActionType.STAR))),
            listOf("\"imap4flags\""),
        ),
        RequireCase(
            "includes imap4flags for add_label",
            testRule(actions = listOf(action(FilterActionType.ADD_LABEL, "X"))),
            listOf("\"imap4flags\""),
        ),
        RequireCase(
            "includes reject for reject action",
            testRule(actions = listOf(action(FilterActionType.REJECT, "No"))),
            listOf("\"reject\""),
        ),
        RequireCase(
            "includes body extension for body conditions",
            testRule(
                conditions =
                    listOf(
                        condition(
                            FilterConditionField.BODY,
                            FilterComparator.CONTAINS,
                            "test",
                        ),
                    ),
            ),
            listOf("\"body\""),
        ),
    ).map { case ->
        DynamicTest.dynamicTest(case.name) {
            assertContainsAll(generateScript(listOf(case.rule)), *case.expected.toTypedArray())
        }
    }

    @Test
    @DisplayName("deduplicates extensions")
    fun `deduplicates extensions`() {
        val script =
            generateScript(
                listOf(
                    testRule(
                        id = "1",
                        actions = listOf(action(FilterActionType.STAR)),
                    ),
                    testRule(
                        id = "2",
                        actions = listOf(action(FilterActionType.MARK_READ)),
                    ),
                ),
            )
        assertEquals(1, "\"imap4flags\"".toRegex().findAll(script).count())
    }

    @Test
    @DisplayName("only considers enabled rules for requires")
    fun `only considers enabled rules for requires`() {
        val requireLine =
            generateScript(
                listOf(
                    testRule(
                        id = "1",
                        enabled = false,
                        actions = listOf(action(FilterActionType.REJECT, "X")),
                    ),
                    testRule(
                        id = "2",
                        actions = listOf(action(FilterActionType.MOVE, "Y")),
                    ),
                ),
            ).lineSequence().first { it.startsWith("require") }
        assertFalse("reject" in requireLine)
        assertTrue("fileinto" in requireLine)
    }

    @TestFactory
    fun escaping(): List<DynamicTest> = listOf(
        EscapeCase(
            "escapes double quotes in values",
            testRule(
                conditions =
                    listOf(
                        condition(
                            FilterConditionField.SUBJECT,
                            FilterComparator.CONTAINS,
                            "say \"hello\"",
                        ),
                    ),
            ),
            "say \\\"hello\\\"",
        ),
        EscapeCase(
            "escapes backslashes in values",
            testRule(
                conditions =
                    listOf(
                        condition(
                            FilterConditionField.SUBJECT,
                            FilterComparator.CONTAINS,
                            "path\\to\\file",
                        ),
                    ),
            ),
            "path\\\\to\\\\file",
        ),
        EscapeCase(
            "escapes folder names in actions",
            testRule(actions = listOf(action(FilterActionType.MOVE, "My \"Folder\""))),
            "fileinto \"My \\\"Folder\\\"\";",
        ),
    ).map { case ->
        DynamicTest.dynamicTest(case.name) {
            assertTrue(case.expected in generateScript(listOf(case.rule)))
        }
    }

    @Test
    @DisplayName("preserves rules through generate â†’ parse cycle")
    fun `preserves rules through generate â†’ parse cycle`() {
        val rules =
            listOf(
                testRule(id = "1", name = "Rule A"),
                testRule(id = "2", name = "Rule B", enabled = false),
                testRule(
                    id = "3",
                    name = "Complex",
                    matchType = FilterMatchType.ANY,
                    conditions =
                        listOf(
                            condition(
                                FilterConditionField.FROM,
                                FilterComparator.CONTAINS,
                                "boss",
                            ),
                            condition(
                                FilterConditionField.SUBJECT,
                                FilterComparator.STARTS_WITH,
                                "URGENT",
                            ),
                        ),
                    actions =
                        listOf(
                            action(FilterActionType.STAR),
                            action(FilterActionType.MARK_READ),
                        ),
                    stopProcessing = true,
                ),
            )
        val result = parseScript(generateScript(rules))
        assertFalse(result.isOpaque)
        assertEquals(rules, result.rules)
    }

    @Test
    @DisplayName("generates multiple rules in order")
    fun `generates multiple rules in order`() {
        val script =
            generateScript(
                listOf(
                    testRule(
                        id = "1",
                        name = "First",
                        actions = listOf(action(FilterActionType.MOVE, "A")),
                    ),
                    testRule(
                        id = "2",
                        name = "Second",
                        actions = listOf(action(FilterActionType.MOVE, "B")),
                    ),
                ),
            )
        assertTrue(script.indexOf("# Rule: First") < script.indexOf("# Rule: Second"))
    }

    @Test
    @DisplayName("skips rules with empty conditions")
    fun `skips rules with empty conditions`() {
        val script =
            generateScript(
                listOf(
                    testRule(
                        name = "Empty",
                        conditions = emptyList(),
                        actions = listOf(action(FilterActionType.KEEP)),
                    ),
                ),
            )
        assertFalse("# Rule: Empty" in script)
        assertFalse("if " in script)
    }

    @Test
    @DisplayName("skips rules with empty actions")
    fun `skips rules with empty actions`() {
        val script = generateScript(listOf(testRule(name = "NoAction", actions = emptyList())))
        assertFalse("# Rule: NoAction" in script)
        assertFalse("if " in script)
    }

    @Test
    @DisplayName("uses X-Unknown for header field without headerName")
    fun `uses X-Unknown for header field without headerName`() {
        val script =
            generateScript(
                listOf(
                    testRule(
                        conditions =
                            listOf(
                                condition(
                                    FilterConditionField.HEADER,
                                    FilterComparator.CONTAINS,
                                    "test",
                                ),
                            ),
                    ),
                ),
            )
        assertTrue("header :contains \"X-Unknown\" \"test\"" in script)
    }

    @Test
    @DisplayName("handles all enabled rules with different extensions combined")
    fun `handles all enabled rules with different extensions combined`() {
        val requireLine =
            generateScript(
                listOf(
                    testRule(
                        id = "1",
                        actions = listOf(action(FilterActionType.MOVE, "A")),
                    ),
                    testRule(
                        id = "2",
                        actions = listOf(action(FilterActionType.REJECT, "No")),
                    ),
                    testRule(
                        id = "3",
                        conditions =
                            listOf(
                                condition(
                                    FilterConditionField.BODY,
                                    FilterComparator.CONTAINS,
                                    "x",
                                ),
                            ),
                        actions = listOf(action(FilterActionType.STAR)),
                    ),
                ),
            ).lineSequence().first { it.startsWith("require") }
        assertContainsAll(
            requireLine,
            "\"fileinto\"",
            "\"reject\"",
            "\"body\"",
            "\"imap4flags\"",
        )
    }

    @Test
    @DisplayName("generates no require line when only keep/discard/stop/forward actions")
    fun `generates no require line when only keep_discard_stop_forward actions`() {
        val script =
            generateScript(
                listOf(
                    testRule(
                        actions =
                            listOf(
                                action(FilterActionType.KEEP),
                                action(FilterActionType.FORWARD, "a@b.com"),
                            ),
                    ),
                ),
            )
        assertFalse("require" in script)
    }

    @Test
    @DisplayName("handles multiple actions on same rule")
    fun `handles multiple actions on same rule`() {
        val script =
            generateScript(
                listOf(
                    testRule(
                        actions =
                            listOf(
                                action(FilterActionType.MOVE, "Folder"),
                                action(FilterActionType.MARK_READ),
                                action(FilterActionType.STAR),
                                action(FilterActionType.STOP),
                            ),
                    ),
                ),
            )
        assertContainsAll(
            script,
            "fileinto \"Folder\";",
            "addflag \"\\\\Seen\";",
            "addflag \"\\\\Flagged\";",
            "stop;",
        )
    }

    @Test
    @DisplayName("generates valid script for all-disabled rules")
    fun `generates valid script for all-disabled rules`() {
        val script =
            generateScript(
                listOf(
                    testRule(id = "1", enabled = false),
                    testRule(id = "2", enabled = false),
                ),
            )
        assertTrue("@metadata:begin" in script)
        assertFalse("if " in script)
        assertFalse("require" in script)
    }

    private fun metadata(script: String) = Json.parseToJsonElement(
        script.substringAfter("@metadata:begin\n").substringBefore("\n@metadata:end"),
    ).jsonObject

    private fun assertContainsAll(actual: String, vararg expected: String) {
        expected.forEach { assertTrue(it in actual, "Missing <$it> in:\n$actual") }
    }
}

private data class ConditionCase(
    val name: String,
    val condition: FilterCondition,
    val expected: String,
    val extra: String? = null,
)

private data class ActionCase(val name: String, val action: FilterAction, val expected: String)

private data class RequireCase(val name: String, val rule: FilterRule, val expected: List<String>)

private data class EscapeCase(val name: String, val rule: FilterRule, val expected: String)
