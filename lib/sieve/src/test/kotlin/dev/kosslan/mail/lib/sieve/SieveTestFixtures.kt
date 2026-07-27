package dev.kosslan.mail.lib.sieve

@Suppress("LongParameterList") // Named defaults keep each RN oracle vector readable.
internal fun testRule(
    id: String = "rule-1",
    name: String = "Test Rule",
    enabled: Boolean = true,
    matchType: FilterMatchType = FilterMatchType.ALL,
    conditions: List<FilterCondition> =
        listOf(
            FilterCondition(
                FilterConditionField.FROM,
                FilterComparator.CONTAINS,
                "test@example.com",
            ),
        ),
    actions: List<FilterAction> =
        listOf(FilterAction(FilterActionType.MOVE, "Archive")),
    stopProcessing: Boolean = false,
    origin: FilterOrigin? = null,
    originLabel: String? = null,
    rawBlock: String? = null,
): FilterRule = FilterRule(
    id = id,
    name = name,
    enabled = enabled,
    matchType = matchType,
    conditions = conditions,
    actions = actions,
    stopProcessing = stopProcessing,
    origin = origin,
    originLabel = originLabel,
    rawBlock = rawBlock,
)

internal fun condition(
    field: FilterConditionField,
    comparator: FilterComparator,
    value: String,
    headerName: String? = null,
): FilterCondition = FilterCondition(field, comparator, value, headerName)

internal fun action(type: FilterActionType, value: String? = null): FilterAction =
    FilterAction(type, value)
