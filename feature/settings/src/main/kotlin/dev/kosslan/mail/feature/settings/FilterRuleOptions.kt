package dev.kosslan.mail.feature.settings

import dev.kosslan.mail.core.data.filter.FilterActionType
import dev.kosslan.mail.core.data.filter.FilterComparator
import dev.kosslan.mail.core.data.filter.FilterConditionField

internal fun FilterConditionField.comparators(): List<FilterComparator> = when (this) {
    FilterConditionField.SIZE ->
        listOf(FilterComparator.GREATER_THAN, FilterComparator.LESS_THAN)

    FilterConditionField.BODY ->
        listOf(FilterComparator.CONTAINS, FilterComparator.IS)

    else ->
        listOf(
            FilterComparator.CONTAINS,
            FilterComparator.NOT_CONTAINS,
            FilterComparator.IS,
            FilterComparator.NOT_IS,
            FilterComparator.STARTS_WITH,
            FilterComparator.ENDS_WITH,
            FilterComparator.MATCHES,
        )
}

internal fun FilterConditionField.defaultComparator(current: FilterComparator): FilterComparator =
    current.takeIf { it in comparators() } ?: comparators().first()

internal fun FilterActionType.requiresValue(): Boolean = this in
    setOf(
        FilterActionType.MOVE,
        FilterActionType.COPY,
        FilterActionType.FORWARD,
        FilterActionType.ADD_LABEL,
        FilterActionType.REJECT,
    )

internal fun FilterActionType.valueLabelResource(): Int = when (this) {
    FilterActionType.MOVE, FilterActionType.COPY -> R.string.filters_mailbox
    FilterActionType.FORWARD -> R.string.filters_email_address
    FilterActionType.ADD_LABEL -> R.string.filters_label
    FilterActionType.REJECT -> R.string.filters_reject_message
    else -> R.string.filters_value
}

internal fun fieldLabelResource(value: FilterConditionField): Int = when (value) {
    FilterConditionField.FROM -> R.string.filter_field_from
    FilterConditionField.TO -> R.string.filter_field_to
    FilterConditionField.CC -> R.string.filter_field_cc
    FilterConditionField.SUBJECT -> R.string.filter_field_subject
    FilterConditionField.HEADER -> R.string.filter_field_header
    FilterConditionField.SIZE -> R.string.filter_field_size
    FilterConditionField.BODY -> R.string.filter_field_body
}

internal fun comparatorLabelResource(value: FilterComparator): Int = when (value) {
    FilterComparator.CONTAINS -> R.string.filter_comparator_contains
    FilterComparator.NOT_CONTAINS -> R.string.filter_comparator_not_contains
    FilterComparator.IS -> R.string.filter_comparator_is
    FilterComparator.NOT_IS -> R.string.filter_comparator_not_is
    FilterComparator.STARTS_WITH -> R.string.filter_comparator_starts_with
    FilterComparator.ENDS_WITH -> R.string.filter_comparator_ends_with
    FilterComparator.MATCHES -> R.string.filter_comparator_matches
    FilterComparator.GREATER_THAN -> R.string.filter_comparator_greater_than
    FilterComparator.LESS_THAN -> R.string.filter_comparator_less_than
}

internal fun actionLabelResource(value: FilterActionType): Int = when (value) {
    FilterActionType.MOVE -> R.string.filter_action_move
    FilterActionType.COPY -> R.string.filter_action_copy
    FilterActionType.FORWARD -> R.string.filter_action_forward
    FilterActionType.MARK_READ -> R.string.filter_action_mark_read
    FilterActionType.STAR -> R.string.filter_action_star
    FilterActionType.ADD_LABEL -> R.string.filter_action_add_label
    FilterActionType.DISCARD -> R.string.filter_action_discard
    FilterActionType.REJECT -> R.string.filter_action_reject
    FilterActionType.KEEP -> R.string.filter_action_keep
    FilterActionType.STOP -> R.string.filter_action_stop
}
