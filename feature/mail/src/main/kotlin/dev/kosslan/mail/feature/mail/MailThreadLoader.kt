package dev.kosslan.mail.feature.mail

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.mail.MailRepository
import dev.kosslan.mail.core.model.EmailBody
import dev.kosslan.mail.core.model.EmailKey
import dev.kosslan.mail.core.model.EmailSummary
import dev.kosslan.mail.core.ui.EmailInlineResource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Loads thread bodies and their inline resources into the active mail state. */
internal class MailThreadLoader(
    private val state: MutableStateFlow<MailUiState>,
    private val senderFavicons: MailSenderFaviconBinding,
) {
    suspend fun load(repository: MailRepository, summary: EmailSummary) {
        val threadResult = repository.thread(summary.threadKey)
        if (threadResult is AppResult.Failure) {
            finishWithError(summary.id, threadResult.error.toMailError())
            return
        }
        val serverOrder = (threadResult as AppResult.Success).value.emailIds
        val prioritizedIds = listOf(summary.id) + serverOrder.filterNot { it == summary.id }
        val bodiesById = mutableMapOf<String, EmailBody>()
        var error: MailError? = null
        prioritizedIds.forEach { emailId ->
            // A conversation never spans accounts, so every member belongs to
            // the account the opened message came from.
            val memberKey = EmailKey(summary.localAccountId, emailId)
            when (val body = repository.emailBody(memberKey)) {
                is AppResult.Success -> {
                    bodiesById[emailId] = body.value
                    publishBodies(summary.id, serverOrder, bodiesById, error)
                }

                is AppResult.Failure -> error = error ?: body.error.toMailError()
            }
        }
        publishBodies(summary.id, serverOrder, bodiesById, error)
        loadInlineResources(repository, summary.id, bodiesById.values)
    }

    private fun publishBodies(
        selectedEmailId: String,
        serverOrder: List<String>,
        bodiesById: Map<String, EmailBody>,
        error: MailError?,
    ) {
        val orderedBodies =
            serverOrder.mapNotNull(bodiesById::get) +
                bodiesById.values.filter { it.summary.id !in serverOrder }
        senderFavicons.load(orderedBodies.map { it.summary.sender?.email })
        state.update { current ->
            val thread = current.thread
            if (thread?.selectedSummary?.id != selectedEmailId) {
                current
            } else {
                current.copy(
                    thread = thread.copy(bodies = orderedBodies, isLoading = false),
                    error = error,
                )
            }
        }
    }

    private suspend fun loadInlineResources(
        repository: MailRepository,
        selectedEmailId: String,
        bodies: Collection<EmailBody>,
    ) {
        bodies
            .flatMap(EmailBody::attachments)
            .filter { it.contentId != null }
            .forEach { attachment ->
                val result = repository.downloadAttachment(attachment)
                if (result is AppResult.Success) {
                    val contentId = attachment.contentId ?: return@forEach
                    publishInlineResource(
                        selectedEmailId,
                        contentId,
                        EmailInlineResource(result.value.type, result.value.bytes),
                    )
                }
            }
    }

    private fun publishInlineResource(
        selectedEmailId: String,
        contentId: String,
        resource: EmailInlineResource,
    ) {
        state.update { current ->
            val thread = current.thread
            if (thread?.selectedSummary?.id != selectedEmailId) {
                current
            } else {
                current.copy(
                    thread =
                        thread.copy(
                            inlineResources = thread.inlineResources + (contentId to resource),
                        ),
                )
            }
        }
    }

    private fun finishWithError(selectedEmailId: String, error: MailError) {
        state.update { current ->
            val thread = current.thread
            if (thread?.selectedSummary?.id != selectedEmailId) {
                current
            } else {
                current.copy(thread = thread.copy(isLoading = false), error = error)
            }
        }
    }
}
