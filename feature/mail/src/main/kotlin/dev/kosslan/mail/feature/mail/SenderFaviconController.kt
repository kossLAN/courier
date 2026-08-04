package dev.kosslan.mail.feature.mail

import dev.kosslan.mail.core.data.avatar.SenderFaviconRepository
import dev.kosslan.mail.core.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class SenderFaviconController(
    private val scope: CoroutineScope,
    private val repository: SenderFaviconRepository,
    private val onLoaded: (String, ByteArray) -> Unit,
    private val onCleared: () -> Unit,
) {
    private val jobs = mutableMapOf<String, Job>()
    private val loadedKeys = mutableSetOf<String>()
    private var enabled = false

    fun setEnabled(value: Boolean, senderEmails: Iterable<String?>) {
        enabled = value
        if (!value) {
            jobs.values.forEach(Job::cancel)
            jobs.clear()
            loadedKeys.clear()
            onCleared()
            return
        }
        load(senderEmails)
    }

    fun load(senderEmails: Iterable<String?>) {
        if (!enabled) {
            return
        }
        senderEmails
            .mapNotNull(::senderFaviconKey)
            .distinct()
            .forEach(::load)
    }

    private fun load(senderEmail: String) {
        if (senderEmail in loadedKeys || jobs[senderEmail]?.isActive == true) {
            return
        }
        val job =
            scope.launch {
                repository.load(senderEmail)?.let { bytes ->
                    if (enabled) {
                        loadedKeys += senderEmail
                        onLoaded(senderEmail, bytes)
                    }
                }
            }
        jobs[senderEmail] = job
        job.invokeOnCompletion {
            jobs.remove(senderEmail, job)
        }
    }
}

internal fun senderFaviconKey(senderEmail: String?): String? =
    senderEmail?.trim()?.lowercase()?.takeIf(String::isNotEmpty)

/**
 * Binds the account's settings stream into mail state: the rows' swipe
 * actions directly, and sender favicons through their controller.
 */
internal class MailSettingsBinding(
    private val scope: CoroutineScope,
    private val settingsRepository: SettingsRepository,
    senderFaviconRepository: SenderFaviconRepository,
    private val state: MutableStateFlow<MailUiState>,
) {
    private var settingsJob: Job? = null
    private val controller =
        SenderFaviconController(
            scope = scope,
            repository = senderFaviconRepository,
            onLoaded = { email, bytes ->
                state.update { current ->
                    current.copy(senderFavicons = current.senderFavicons + (email to bytes))
                }
            },
            onCleared = {
                state.update { it.copy(senderFavicons = emptyMap()) }
            },
        )

    fun activate(accountId: String) {
        settingsJob?.cancel()
        controller.setEnabled(value = false, senderEmails = emptyList())
        settingsJob =
            scope.launch {
                settingsRepository.observe(accountId).collect { settings ->
                    val enabled = settings.privacy.showSenderFavicons
                    state.update {
                        it.copy(
                            showSenderFavicons = enabled,
                            swipe = settings.swipe.sanitized(),
                        )
                    }
                    controller.setEnabled(
                        value = enabled,
                        senderEmails = state.value.senderEmails(),
                    )
                }
            }
    }

    fun load(senderEmails: Iterable<String?>) {
        controller.load(senderEmails)
    }
}
