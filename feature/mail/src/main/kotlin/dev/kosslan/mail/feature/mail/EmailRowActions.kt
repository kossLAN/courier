package dev.kosslan.mail.feature.mail

import dev.kosslan.mail.core.model.EmailSummary

/** Everything a message row can do, so lists don't grow one callback per verb. */
internal data class EmailRowActions(
    val onSelect: (EmailSummary) -> Unit,
    val onFlagChange: (EmailSummary, Boolean) -> Unit,
    val onSetSeen: (EmailSummary, Boolean) -> Unit,
    val onDelete: (EmailSummary) -> Unit,
    val onMarkSpam: (EmailSummary) -> Unit,
)
