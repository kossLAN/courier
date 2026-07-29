package dev.kosslan.mail.feature.mail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.common.Clock
import dev.kosslan.mail.core.data.compose.ComposeDraftFactory
import dev.kosslan.mail.core.data.compose.ComposeDraftOptions
import dev.kosslan.mail.core.data.compose.ComposeRepositories
import dev.kosslan.mail.core.data.compose.withRichTextHtml
import dev.kosslan.mail.core.data.contact.ContactRepository
import dev.kosslan.mail.core.data.mail.MailRepository
import dev.kosslan.mail.core.data.session.AccountSessionManager
import dev.kosslan.mail.core.model.ComposeBodyFormat
import dev.kosslan.mail.core.model.EmailAddress
import dev.kosslan.mail.core.model.EmailKey
import dev.kosslan.mail.core.model.MailDraft
import java.time.Instant
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
@Suppress("TooManyFunctions") // One screen ViewModel keeps each compose action narrowly scoped.
public class ComposeViewModel @Inject internal constructor(
    private val accountSessionManager: AccountSessionManager,
    private val clock: Clock,
) : ViewModel() {
    private val mutableState = MutableStateFlow(ComposeUiState())
    private val effectChannel = Channel<ComposeEffect>(Channel.BUFFERED)
    private var repositories: ComposeRepositories? = null
    private var mailRepository: MailRepository? = null
    private var contactRepository: ContactRepository? = null
    private var autosaveJob: Job? = null
    private var identityJob: Job? = null
    private var templateJob: Job? = null
    private var suggestionJob: Job? = null
    private var startJob: Job? = null
    private var activeRequestId: String? = null
    private var draftEdited = false

    internal val state: StateFlow<ComposeUiState> = mutableState.asStateFlow()
    internal val effects: Flow<ComposeEffect> = effectChannel.receiveAsFlow()

    internal fun onAction(action: ComposeAction) {
        if (handleChromeAction(action)) {
            return
        }
        when (action) {
            is ComposeAction.Start -> start(action)

            is ComposeAction.ToChanged,
            is ComposeAction.CcChanged,
            is ComposeAction.BccChanged,
            -> updateRecipients(action)

            is ComposeAction.RecipientSuggestionSelected -> selectRecipient(action)

            is ComposeAction.SubjectChanged,
            is ComposeAction.RichBodyChanged,
            is ComposeAction.PlainBodyChanged,
            is ComposeAction.BodyFormatChanged,
            is ComposeAction.IdentitySelected,
            is ComposeAction.AttachmentAdded,
            is ComposeAction.AttachmentRemoved,
            is ComposeAction.TemplateSelected,
            -> updateDraft(action)

            is ComposeAction.TemplateSaved -> saveTemplate(action.name, action.liveHtml)

            is ComposeAction.TemplateDeleted -> deleteTemplate(action.templateId)

            is ComposeAction.SendRequested -> send(action.liveHtml, holdForSeconds = null)

            is ComposeAction.ScheduleRequested ->
                send(action.liveHtml, holdForSeconds = action.delaySeconds.toDouble())

            is ComposeAction.CancelQueuedSend ->
                viewModelScope.launch {
                    repositories?.drafts?.cancelUndoSend(action.draftId)
                }

            ComposeAction.EditorClosed -> persistOnClose()

            else -> Unit
        }
    }

    private fun handleChromeAction(action: ComposeAction): Boolean {
        when (action) {
            ComposeAction.ToggleCcBcc ->
                mutableState.update { it.copy(showCcBcc = !it.showCcBcc) }

            ComposeAction.AddAttachment -> effectChannel.trySend(ComposeEffect.ChooseAttachment)

            ComposeAction.DismissRecipientSuggestions ->
                mutableState.update {
                    it.copy(recipientSuggestions = emptyList(), activeRecipientField = null)
                }

            ComposeAction.DismissError -> mutableState.update { it.copy(error = null) }

            else -> return false
        }
        return true
    }

    private fun updateRecipients(action: ComposeAction) {
        when (action) {
            is ComposeAction.ToChanged -> {
                editRecipients(to = action.value)
                observeSuggestions(RecipientField.TO, action.value)
            }

            is ComposeAction.CcChanged -> {
                editRecipients(cc = action.value)
                observeSuggestions(RecipientField.CC, action.value)
            }

            is ComposeAction.BccChanged -> {
                editRecipients(bcc = action.value)
                observeSuggestions(RecipientField.BCC, action.value)
            }

            else -> Unit
        }
    }

    private fun updateDraft(action: ComposeAction) {
        when (action) {
            is ComposeAction.SubjectChanged -> editDraft { it.copy(subject = action.value) }

            is ComposeAction.RichBodyChanged ->
                editDraft { draft -> draft.withRichTextHtml(action.html, now) }

            is ComposeAction.PlainBodyChanged ->
                editDraft {
                    it.copy(
                        bodyFormat = ComposeBodyFormat.PLAIN_TEXT,
                        htmlBody = null,
                        textBody = action.text,
                    )
                }

            is ComposeAction.BodyFormatChanged ->
                editDraft { it.withBodyFormat(action.format) }

            is ComposeAction.IdentitySelected -> {
                val identity =
                    state.value.identities.firstOrNull { it.id == action.identityId } ?: return
                editDraft {
                    it.copy(
                        identityId = identity.id,
                        from = EmailAddress(identity.name, identity.email),
                    )
                }
            }

            is ComposeAction.AttachmentAdded ->
                editDraft { it.copy(attachments = it.attachments + action.attachment) }

            is ComposeAction.AttachmentRemoved ->
                editDraft {
                    it.copy(
                        attachments =
                            it.attachments.filterNot { item ->
                                item.id == action.attachmentId
                            },
                    )
                }

            is ComposeAction.TemplateSelected ->
                editDraft {
                    it.copy(subject = action.template.subject)
                        .withRichTextHtml(action.template.body, now)
                }

            else -> Unit
        }
    }

    private fun start(action: ComposeAction.Start) {
        if (activeRequestId == action.request.instanceId) return
        activeRequestId = action.request.instanceId
        draftEdited = false
        autosaveJob?.cancel()
        identityJob?.cancel()
        templateJob?.cancel()
        suggestionJob?.cancel()
        startJob?.cancel()
        mutableState.value =
            ComposeUiState(
                accountId = action.accountId,
                isLoading = true,
            )
        repositories = accountSessionManager.composeRepositories(action.accountId)
        mailRepository = accountSessionManager.mailRepository(action.accountId)
        contactRepository = accountSessionManager.contactRepository(action.accountId)
        val active = repositories
        if (active == null) {
            mutableState.value =
                ComposeUiState(
                    accountId = action.accountId,
                    isLoading = false,
                    error = ComposeError.SESSION,
                )
            return
        }
        startCollectors(active)
        startJob =
            viewModelScope.launch {
                launch { contactRepository?.refresh() }
                active.identities.refresh()
                loadInitialDraft(action, active)
            }
    }

    private suspend fun loadInitialDraft(
        action: ComposeAction.Start,
        active: ComposeRepositories,
    ) {
        val restored = action.request.draftId?.let { active.drafts.draft(it) }
        val sourceResult =
            action.request.sourceEmailId
                ?.takeIf { restored == null }
                ?.let { mailRepository?.emailBody(EmailKey(action.accountId, it)) }
        val identities = active.identities.identities.first()
        val identity = identities.defaultIdentity(accountEmail(action.accountId))
        val draft =
            restored
                ?: ComposeDraftFactory.create(
                    id = UUID.randomUUID().toString(),
                    mode = action.request.mode,
                    source = (sourceResult as? AppResult.Success)?.value ?: action.request.source,
                    identity = identity,
                    now = now,
                    options =
                        ComposeDraftOptions(
                            locale = Locale.getDefault(),
                            unknownSenderLabel = action.unknownSenderLabel,
                        ),
                )
        val saveResult = active.drafts.saveDraft(draft)
        mutableState.value =
            draft
                .toUiState(action.accountId, state.value)
                .copy(
                    identities = identities,
                    error = saveResult.composeFailureError() ?: sourceResult?.composeFailureError(),
                )
    }

    private suspend fun accountEmail(accountId: String): String? = accountSessionManager.accounts
        .first()
        .accounts
        .firstOrNull { it.id == accountId }
        ?.email

    private fun startCollectors(active: ComposeRepositories) {
        identityJob?.cancel()
        templateJob?.cancel()
        identityJob =
            viewModelScope.launch {
                active.identities.identities.collect { identities ->
                    mutableState.update { it.copy(identities = identities) }
                }
            }
        templateJob =
            viewModelScope.launch {
                active.templates.templates.collect { templates ->
                    mutableState.update { it.copy(templates = templates) }
                }
            }
    }

    private fun editRecipients(
        to: String = state.value.toText,
        cc: String = state.value.ccText,
        bcc: String = state.value.bccText,
    ) {
        mutableState.update { it.copy(toText = to, ccText = cc, bccText = bcc) }
        editDraft {
            it.copy(
                to = to.parseAddresses(),
                cc = cc.parseAddresses(),
                bcc = bcc.parseAddresses(),
            )
        }
    }

    private fun observeSuggestions(field: RecipientField, value: String) {
        suggestionJob?.cancel()
        val contacts = contactRepository
        if (contacts == null || value.substringAfterLast(',').trim().isEmpty()) {
            mutableState.update {
                it.copy(recipientSuggestions = emptyList(), activeRecipientField = null)
            }
            return
        }
        suggestionJob =
            viewModelScope.launch {
                contacts.autocomplete(value).collect { suggestions ->
                    mutableState.update {
                        it.copy(
                            recipientSuggestions = suggestions,
                            activeRecipientField = field,
                        )
                    }
                }
            }
    }

    private fun selectRecipient(action: ComposeAction.RecipientSuggestionSelected) {
        val selected =
            when (action.field) {
                RecipientField.TO -> state.value.toText.withSuggestion(action.suggestion)
                RecipientField.CC -> state.value.ccText.withSuggestion(action.suggestion)
                RecipientField.BCC -> state.value.bccText.withSuggestion(action.suggestion)
            }
        when (action.field) {
            RecipientField.TO -> editRecipients(to = selected)
            RecipientField.CC -> editRecipients(cc = selected)
            RecipientField.BCC -> editRecipients(bcc = selected)
        }
        suggestionJob?.cancel()
        mutableState.update {
            it.copy(recipientSuggestions = emptyList(), activeRecipientField = null)
        }
    }

    /**
     * Closing the editor makes the server Drafts mailbox the draft's one
     * canonical home: an edited draft replaces the server copy it continues,
     * while an untouched editor leaves no local litter behind. An upload
     * failure keeps the durable local draft for a later retry, and a draft
     * already consumed or scheduled by a send is left alone.
     */
    private fun persistOnClose() {
        val active = repositories?.drafts ?: return
        val draft = state.value.draft ?: return
        val edited = draftEdited
        autosaveJob?.cancel()
        viewModelScope.launch {
            val stored = active.draft(draft.id)
            if (stored == null || stored.pendingSendAt != null) return@launch
            if (!edited) {
                active.deleteDraft(draft.id)
                return@launch
            }
            active.saveDraft(draft)
            val draftMailboxId = mailRepository.draftsMailboxId() ?: return@launch
            active.syncDraftToServer(draft.id, draftMailboxId)
        }
    }

    private fun editDraft(transform: (MailDraft) -> MailDraft) {
        val current = state.value.draft ?: return
        val updated = transform(current).copy(updatedAt = now)
        draftEdited = true
        mutableState.update { it.copy(draft = updated, isSaving = true, error = null) }
        autosaveJob?.cancel()
        autosaveJob =
            viewModelScope.launch {
                delay(AUTOSAVE_DELAY_MILLIS)
                val result = repositories?.drafts?.saveDraft(updated)
                mutableState.update {
                    it.copy(
                        isSaving = false,
                        error = (result as? AppResult.Failure)?.error?.toComposeError(),
                    )
                }
            }
    }

    private fun send(liveHtml: String?, holdForSeconds: Double?) {
        val active = repositories?.drafts ?: return
        val current = state.value.draft ?: return
        val prepared =
            if (current.bodyFormat == ComposeBodyFormat.RICH_TEXT && liveHtml != null) {
                current.withRichTextHtml(liveHtml, now)
            } else {
                current
            }
        viewModelScope.launch {
            autosaveJob?.cancel()
            mutableState.update { it.copy(isSending = true, error = null, draft = prepared) }
            val saveResult = active.saveDraft(prepared)
            if (saveResult is AppResult.Failure) {
                mutableState.update {
                    it.copy(isSending = false, error = saveResult.error.toComposeError())
                }
                return@launch
            }
            val sent = mailRepository.sentMailboxId()
            val validationError = prepared.validationError(sent)
            if (validationError != null) {
                mutableState.update { it.copy(isSending = false, error = validationError) }
                return@launch
            }
            val destinationMailboxId = checkNotNull(sent)
            val result =
                if (holdForSeconds != null) {
                    active.sendDraft(prepared.id, destinationMailboxId, holdForSeconds)
                } else {
                    active.queueUndoSend(prepared.id, destinationMailboxId, UNDO_SEND_SECONDS)
                }
            mutableState.update {
                it.copy(isSending = false, error = result.composeFailureError())
            }
            if (result is AppResult.Success) {
                effectChannel.send(
                    if (holdForSeconds == null) {
                        ComposeEffect.Queued(prepared.id)
                    } else {
                        ComposeEffect.Sent
                    },
                )
            }
        }
    }

    private fun saveTemplate(name: String, liveHtml: String?) {
        if (name.isBlank()) return
        val active = repositories?.templates
        val draft = state.value.draft
        if (active != null && draft != null) {
            val timestamp = now
            val template =
                dev.kosslan.mail.core.model.EmailTemplate(
                    id = UUID.randomUUID().toString(),
                    name = name.trim(),
                    subject = draft.subject,
                    body = liveHtml ?: draft.htmlBody ?: draft.textBody,
                    createdAt = timestamp,
                    updatedAt = timestamp,
                )
            viewModelScope.launch {
                val result = active.save(template)
                mutableState.update { it.copy(error = result.composeFailureError()) }
            }
        }
    }

    private fun deleteTemplate(templateId: String) {
        viewModelScope.launch {
            val result = repositories?.templates?.delete(templateId) ?: return@launch
            mutableState.update { it.copy(error = result.composeFailureError()) }
        }
    }

    private val now: Instant
        get() = Instant.ofEpochMilli(clock.nowEpochMillis())
}

private const val AUTOSAVE_DELAY_MILLIS = 3_000L
private const val UNDO_SEND_SECONDS = 5L
