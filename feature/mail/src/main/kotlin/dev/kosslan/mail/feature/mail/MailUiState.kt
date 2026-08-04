package dev.kosslan.mail.feature.mail

import dev.kosslan.mail.core.data.session.UNIFIED_ACCOUNT_ID
import dev.kosslan.mail.core.model.EmailAttachment
import dev.kosslan.mail.core.model.EmailBody
import dev.kosslan.mail.core.model.EmailKey
import dev.kosslan.mail.core.model.EmailPage
import dev.kosslan.mail.core.model.EmailSummary
import dev.kosslan.mail.core.model.MailDraft
import dev.kosslan.mail.core.model.Mailbox
import dev.kosslan.mail.core.model.SwipeSettings
import dev.kosslan.mail.core.ui.EmailInlineResource
import java.time.Instant

internal data class MailUiState(
    val accountId: String? = null,
    val mailboxes: List<Mailbox> = emptyList(),
    val selectedMailboxId: String? = null,
    val searchQuery: String = "",
    val inboxFilter: InboxFilter = InboxFilter.ALL,
    val page: EmailPage = EmailPage(emptyList(), "", 0),
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isOnline: Boolean = true,
    val pendingMutationCount: Int = 0,
    val error: MailError? = null,
    val thread: ThreadUiState? = null,
    val drafts: List<MailDraft> = emptyList(),
    val now: Instant = Instant.EPOCH,
    val showSenderFavicons: Boolean = false,
    val senderFavicons: Map<String, ByteArray> = emptyMap(),
    val swipe: SwipeSettings = SwipeSettings(),
)

/**
 * Lookup with identity tied to the favicon data alone, so remembered
 * instances keep list rows skippable across unrelated state changes.
 */
internal fun senderFaviconLookup(
    favicons: Map<String, ByteArray>,
    enabled: Boolean,
): (String?) -> ByteArray? = { senderEmail ->
    if (enabled) senderFaviconKey(senderEmail)?.let(favicons::get) else null
}

internal fun MailUiState.senderEmails(): List<String?> = page.emails.map { it.sender?.email } +
    thread?.bodies.orEmpty().map { it.summary.sender?.email }

/**
 * Patches the open thread's cached seen state so the read/unread toggle
 * reflects a mutation immediately, before the repository round-trips.
 */
internal fun MailUiState.withThreadSeen(emailId: String, seen: Boolean): MailUiState {
    val openThread = thread ?: return this
    return copy(
        thread =
            openThread.copy(
                selectedSummary =
                    if (openThread.selectedSummary.id == emailId) {
                        openThread.selectedSummary.withSeen(seen)
                    } else {
                        openThread.selectedSummary
                    },
                bodies =
                    openThread.bodies.map { body ->
                        if (body.summary.id == emailId) {
                            body.copy(summary = body.summary.withSeen(seen))
                        } else {
                            body
                        }
                    },
            ),
    )
}

internal enum class InboxFilter {
    ALL,
    UNREAD,
    STARRED,
    ATTACHMENTS,
}

/** Whether this screen shows every connected account's inbox as one list. */
internal fun MailUiState.isUnified(): Boolean = accountId == UNIFIED_ACCOUNT_ID

internal fun MailUiState.hasMoreEmails(): Boolean = page.emails.size < page.total

internal fun MailUiState.canLoadMore(): Boolean = !isRefreshing && !isLoadingMore && hasMoreEmails()

internal fun MailUiState.visibleEmails(): List<EmailSummary> {
    val query = searchQuery.trim()
    return page.emails.filter { email ->
        email.matches(inboxFilter) && (query.isEmpty() || email.matches(query))
    }
}

internal fun EmailSummary.matches(filter: InboxFilter): Boolean = when (filter) {
    InboxFilter.ALL -> true
    InboxFilter.UNREAD -> isUnread
    InboxFilter.STARRED -> isFlagged
    InboxFilter.ATTACHMENTS -> hasAttachment
}

internal fun EmailSummary.matches(query: String): Boolean =
    sender?.name?.contains(query, ignoreCase = true) == true ||
        sender?.email?.contains(query, ignoreCase = true) == true ||
        subject?.contains(query, ignoreCase = true) == true ||
        preview?.contains(query, ignoreCase = true) == true

internal data class ThreadUiState(
    val selectedSummary: EmailSummary,
    val bodies: List<EmailBody> = emptyList(),
    val activeEmailId: String = selectedSummary.id,
    val isLoading: Boolean = true,
    val allowRemoteContent: Boolean = false,
    val inlineResources: Map<String, EmailInlineResource> = emptyMap(),
)

internal enum class MailError {
    SESSION_UNAVAILABLE,
    AUTHENTICATION,
    NETWORK,
    RATE_LIMITED,
    SERVER,
    STORAGE,
    DOWNLOAD,
}

internal sealed interface MailAction {
    /**
     * @property composeAccountId account that owns new mail, drafts and the
     *   send queue; the merged inbox is not an account of its own
     */
    data class AccountChanged(val accountId: String, val composeAccountId: String = accountId) :
        MailAction

    data class NotificationSelected(val deepLink: MailDeepLink) : MailAction

    data object Refresh : MailAction

    data object LoadMore : MailAction

    data class SearchChanged(val query: String) : MailAction

    data class InboxFilterSelected(val filter: InboxFilter) : MailAction

    data class MailboxSelected(val mailboxId: String) : MailAction

    data class EmailSelected(val email: EmailSummary) : MailAction

    data class FlagChanged(val email: EmailSummary, val flagged: Boolean) : MailAction

    data class MarkUnread(val email: EmailSummary) : MailAction

    data class MarkRead(val email: EmailSummary) : MailAction

    data class MarkSpam(val email: EmailSummary) : MailAction

    data class DeleteEmail(val email: EmailKey) : MailAction

    data object BackToInbox : MailAction

    data class ThreadMessageSelected(val emailId: String) : MailAction

    data object AllowRemoteContent : MailAction

    data class LinkSelected(val url: String) : MailAction

    data class AttachmentSelected(val attachment: EmailAttachment) : MailAction

    data class AttachmentDestinationSelected(val uri: String?) : MailAction

    data object DismissError : MailAction
}

internal sealed interface MailEffect {
    data class ConfirmLink(val url: String) : MailEffect

    data class ChooseAttachmentDestination(val name: String, val type: String) : MailEffect
}
