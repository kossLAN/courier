package dev.kosslan.mail.core.data.mail

import dev.kosslan.mail.core.model.AccountSummary
import dev.kosslan.mail.core.model.UnifiedEmailSummary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

internal data class UnifiedInboxSource(val account: AccountSummary, val repository: MailRepository)

internal class UnifiedInboxAggregator(private val sources: Flow<List<UnifiedInboxSource>>) {
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(): Flow<List<UnifiedEmailSummary>> = sources.flatMapLatest { currentSources ->
        if (currentSources.isEmpty()) {
            flowOf(emptyList())
        } else {
            combine(currentSources.map(UnifiedInboxSource::observeInbox)) { pages ->
                mergeUnifiedInbox(pages.toList())
            }
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
private fun UnifiedInboxSource.observeInbox(): Flow<List<UnifiedEmailSummary>> =
    repository.observeMailboxes().flatMapLatest { mailboxes ->
        val inboxId =
            mailboxes.firstOrNull { mailbox ->
                mailbox.role.equals(INBOX_ROLE, ignoreCase = true)
            }?.id
        if (inboxId == null) {
            flowOf(emptyList())
        } else {
            repository.observeEmails(inboxId).map { page ->
                page.emails.map { email ->
                    UnifiedEmailSummary(
                        accountId = account.id,
                        accountName = account.displayName,
                        accountEmail = account.email,
                        email = email,
                    )
                }
            }
        }
    }

internal fun mergeUnifiedInbox(pages: List<List<UnifiedEmailSummary>>): List<UnifiedEmailSummary> =
    pages
        .flatten()
        .sortedWith(
            compareByDescending<UnifiedEmailSummary> { it.email.receivedAt }
                .thenBy(UnifiedEmailSummary::accountId)
                .thenBy { it.email.id },
        )

private const val INBOX_ROLE = "inbox"
