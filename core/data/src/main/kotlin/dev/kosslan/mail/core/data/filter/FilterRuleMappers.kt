package dev.kosslan.mail.core.data.filter

import dev.kosslan.mail.lib.sieve.FilterAction as LibAction
import dev.kosslan.mail.lib.sieve.FilterActionType as LibActionType
import dev.kosslan.mail.lib.sieve.FilterComparator as LibComparator
import dev.kosslan.mail.lib.sieve.FilterCondition as LibCondition
import dev.kosslan.mail.lib.sieve.FilterConditionField as LibConditionField
import dev.kosslan.mail.lib.sieve.FilterMatchType as LibMatchType
import dev.kosslan.mail.lib.sieve.FilterOrigin as LibOrigin
import dev.kosslan.mail.lib.sieve.FilterRule as LibRule

internal fun LibRule.toDomain(): FilterRule = FilterRule(
    id = id,
    name = name,
    enabled = enabled,
    matchType = matchType.toDomain(),
    conditions = conditions.map(LibCondition::toDomain),
    actions = actions.map(LibAction::toDomain),
    stopProcessing = stopProcessing,
    origin = origin?.toDomain(),
    originLabel = originLabel,
    rawBlock = rawBlock,
)

internal fun FilterRule.toLib(): LibRule = LibRule(
    id = id,
    name = name,
    enabled = enabled,
    matchType = matchType.toLib(),
    conditions = conditions.map(FilterCondition::toLib),
    actions = actions.map(FilterAction::toLib),
    stopProcessing = stopProcessing,
    origin = origin?.toLib(),
    originLabel = originLabel,
    rawBlock = rawBlock,
)

private fun LibCondition.toDomain(): FilterCondition = FilterCondition(
    field = FilterConditionField.valueOf(field.name),
    comparator = FilterComparator.valueOf(comparator.name),
    value = value,
    headerName = headerName,
)

private fun FilterCondition.toLib(): LibCondition = LibCondition(
    field = LibConditionField.valueOf(field.name),
    comparator = LibComparator.valueOf(comparator.name),
    value = value,
    headerName = headerName,
)

private fun LibAction.toDomain(): FilterAction =
    FilterAction(type = FilterActionType.valueOf(type.name), value = value)

private fun FilterAction.toLib(): LibAction =
    LibAction(type = LibActionType.valueOf(type.name), value = value)

private fun LibMatchType.toDomain(): FilterMatchType = FilterMatchType.valueOf(name)

private fun FilterMatchType.toLib(): LibMatchType = LibMatchType.valueOf(name)

private fun LibOrigin.toDomain(): FilterOrigin = FilterOrigin.valueOf(name)

private fun FilterOrigin.toLib(): LibOrigin = LibOrigin.valueOf(name)
