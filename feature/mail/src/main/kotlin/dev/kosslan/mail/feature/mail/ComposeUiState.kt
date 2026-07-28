package dev.kosslan.mail.feature.mail

import dev.kosslan.mail.core.model.ComposeBodyFormat
import dev.kosslan.mail.core.model.ComposeMode
import dev.kosslan.mail.core.model.ContactSuggestion
import dev.kosslan.mail.core.model.DraftAttachment
import dev.kosslan.mail.core.model.EmailBody
import dev.kosslan.mail.core.model.EmailTemplate
import dev.kosslan.mail.core.model.MailDraft
import dev.kosslan.mail.core.model.MailIdentity
import java.util.UUID

internal data class ComposeRequest(
    val instanceId: String = UUID.randomUUID().toString(),
    val mode: ComposeMode = ComposeMode.NEW,
    val source: EmailBody? = null,
    val draftId: String? = null,
    /** Draft email whose body seeds the editor when no local draft exists. */
    val sourceEmailId: String? = null,
)

internal data class ComposeUiState(
    val accountId: String? = null,
    val draft: MailDraft? = null,
    val toText: String = "",
    val ccText: String = "",
    val bccText: String = "",
    val identities: List<MailIdentity> = emptyList(),
    val templates: List<EmailTemplate> = emptyList(),
    val recipientSuggestions: List<ContactSuggestion> = emptyList(),
    val activeRecipientField: RecipientField? = null,
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val isSending: Boolean = false,
    val showCcBcc: Boolean = false,
    val error: ComposeError? = null,
)

internal enum class ComposeError {
    SESSION,
    RECIPIENT,
    IDENTITY,
    SENT_MAILBOX,
    NETWORK,
    SERVER,
    STORAGE,
}

internal sealed interface ComposeAction {
    data class Start(
        val accountId: String,
        val request: ComposeRequest,
        val unknownSenderLabel: String,
    ) : ComposeAction

    data class ToChanged(val value: String) : ComposeAction

    data class CcChanged(val value: String) : ComposeAction

    data class BccChanged(val value: String) : ComposeAction

    data class RecipientSuggestionSelected(
        val field: RecipientField,
        val suggestion: ContactSuggestion,
    ) : ComposeAction

    data class SubjectChanged(val value: String) : ComposeAction

    data class RichBodyChanged(val html: String) : ComposeAction

    data class PlainBodyChanged(val text: String) : ComposeAction

    data class BodyFormatChanged(val format: ComposeBodyFormat) : ComposeAction

    data class IdentitySelected(val identityId: String) : ComposeAction

    data class AttachmentAdded(val attachment: DraftAttachment) : ComposeAction

    data class AttachmentRemoved(val attachmentId: String) : ComposeAction

    data class TemplateSelected(val template: EmailTemplate) : ComposeAction

    data class TemplateSaved(val name: String, val liveHtml: String?) : ComposeAction

    data class TemplateDeleted(val templateId: String) : ComposeAction

    data class SendRequested(val liveHtml: String?) : ComposeAction

    data class ScheduleRequested(val liveHtml: String?, val delaySeconds: Long) : ComposeAction

    data class CancelQueuedSend(val draftId: String) : ComposeAction

    data object EditorClosed : ComposeAction

    data object ToggleCcBcc : ComposeAction

    data object AddAttachment : ComposeAction

    data object DismissRecipientSuggestions : ComposeAction

    data object DismissError : ComposeAction
}

internal enum class RecipientField {
    TO,
    CC,
    BCC,
}

internal sealed interface ComposeEffect {
    data object ChooseAttachment : ComposeEffect

    data object Sent : ComposeEffect

    data class Queued(val draftId: String) : ComposeEffect
}
