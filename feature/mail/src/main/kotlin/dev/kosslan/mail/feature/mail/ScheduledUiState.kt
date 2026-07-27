package dev.kosslan.mail.feature.mail

import dev.kosslan.mail.core.model.ScheduledMessage

internal data class ScheduledUiState(
    val accountId: String? = null,
    val messages: List<ScheduledMessage> = emptyList(),
    val isLoading: Boolean = true,
    val error: ComposeError? = null,
)

internal sealed interface ScheduledAction {
    data class Start(val accountId: String) : ScheduledAction

    data class Cancel(val submissionId: String) : ScheduledAction

    data object Refresh : ScheduledAction

    data object DismissError : ScheduledAction
}
