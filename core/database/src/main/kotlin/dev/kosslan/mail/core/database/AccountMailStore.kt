package dev.kosslan.mail.core.database

import java.io.Closeable
import kotlinx.coroutines.flow.Flow

/** Offline mail state stored in the database belonging to one account. */
@Suppress("TooManyFunctions") // Aggregate account-store boundary delegates to focused DAOs.
public interface AccountMailStore : Closeable {
    /** Observes the complete cached mailbox snapshot in display order. */
    public fun observeMailboxes(): Flow<List<StoredMailbox>>

    /** Atomically replaces the complete cached mailbox snapshot. */
    public suspend fun replaceMailboxes(mailboxes: List<StoredMailbox>)

    /** Observes cached emails for [mailboxId] in server query order. */
    public fun observeEmailPage(mailboxId: String): Flow<StoredEmailPage>

    /** Atomically replaces a server query page beginning at [position]. */
    public suspend fun replaceEmailPage(
        mailboxId: String,
        position: Int,
        emails: List<StoredEmail>,
        queryState: String,
        total: Int,
    )

    /** Returns a cached email summary, or `null` when it is not cached. */
    public suspend fun email(id: String): StoredEmail?

    /** Captures all cached state required to restore an email after an optimistic mutation. */
    public suspend fun emailMutationSnapshot(emailId: String): StoredEmailMutationSnapshot?

    /** Atomically restores a previously captured optimistic-mutation [snapshot]. */
    public suspend fun restoreEmailMutation(snapshot: StoredEmailMutationSnapshot)

    /** Inserts or replaces a cached renderable email body. */
    public suspend fun upsertEmailBody(body: StoredEmailBody)

    /** Returns a cached renderable email body, or `null` when absent. */
    public suspend fun emailBody(emailId: String): StoredEmailBody?

    /** Returns size and LRU metadata for every cached email body. */
    public suspend fun emailBodyCacheEntries(): List<StoredEmailBodyCacheEntry> = emptyList()

    /** Deletes one cached body without deleting its email summary. */
    public suspend fun deleteEmailBody(emailId: String) {}

    /** Inserts or replaces an ordered cached thread. */
    public suspend fun upsertThread(thread: StoredThread)

    /** Returns an ordered cached thread, or `null` when absent. */
    public suspend fun thread(id: String): StoredThread?

    /** Optimistically replaces the complete keyword set for one cached email. */
    public suspend fun updateEmailKeywords(emailId: String, keywords: Set<String>)

    /** Optimistically replaces mailbox membership and removes stale query memberships. */
    public suspend fun updateEmailMailboxes(emailId: String, mailboxIds: Set<String>)

    /** Optimistically removes one email and its cached body. */
    public suspend fun destroyEmail(emailId: String)

    /** Reads a collection state token used by incremental synchronization. */
    public suspend fun syncState(collection: String): String?

    /** Persists a collection state token used by incremental synchronization. */
    public suspend fun setSyncState(collection: String, state: String)

    /** Returns durable outbox operations in oldest-first order. */
    public suspend fun outboxOperations(): List<StoredOutboxOperation>

    /** Atomically replaces this account's complete durable outbox. */
    public suspend fun replaceOutboxOperations(operations: List<StoredOutboxOperation>)

    /** Observes the number of durable operations waiting to converge. */
    public fun observeOutboxCount(): Flow<Int>

    /** Observes local drafts in most-recently-edited order. */
    public fun observeDrafts(): Flow<List<StoredDraft>>

    /** Returns one process-death-safe draft snapshot. */
    public suspend fun draft(id: String): StoredDraft?

    /** Returns drafts awaiting a WorkManager-backed undo-send deadline. */
    public suspend fun pendingDrafts(): List<StoredDraft>

    /** Inserts or replaces one complete autosaved draft snapshot. */
    public suspend fun upsertDraft(draft: StoredDraft)

    /** Permanently removes one local draft. */
    public suspend fun deleteDraft(id: String)

    /** Observes the cached submission identities available offline. */
    public fun observeIdentities(): Flow<List<StoredIdentity>>

    /** Atomically replaces the complete cached identity snapshot. */
    public suspend fun replaceIdentities(identities: List<StoredIdentity>)

    /** Observes local reusable email templates. */
    public fun observeEmailTemplates(): Flow<List<StoredEmailTemplate>>

    /** Inserts or replaces one local email template. */
    public suspend fun upsertEmailTemplate(template: StoredEmailTemplate)

    /** Permanently removes one local email template. */
    public suspend fun deleteEmailTemplate(id: String)

    /** Atomically records [emailId], returning false when it was already notified. */
    public suspend fun markEmailNotified(emailId: String, notifiedAtEpochMillis: Long): Boolean

    /** Removes notification dedupe entries older than [beforeEpochMillis]. */
    public suspend fun pruneNotifiedEmails(beforeEpochMillis: Long)

    /** Observes calendar metadata across the primary and shared JMAP accounts. */
    public fun observeCalendars(): Flow<List<StoredCalendar>>

    /** Replaces calendar metadata belonging only to [accountId]. */
    public suspend fun replaceCalendars(accountId: String, calendars: List<StoredCalendar>)

    /** Observes normalized raw calendar events across JMAP accounts. */
    public fun observeCalendarEvents(): Flow<List<StoredCalendarEvent>>

    /** Returns one normalized raw event from its owning JMAP account. */
    public suspend fun calendarEvent(accountId: String, id: String): StoredCalendarEvent?

    /** Replaces raw events belonging only to [accountId]. */
    public suspend fun replaceCalendarEvents(accountId: String, events: List<StoredCalendarEvent>)

    /** Inserts or replaces one normalized raw calendar event. */
    public suspend fun upsertCalendarEvent(event: StoredCalendarEvent)

    /** Deletes one raw calendar event from its owning JMAP account. */
    public suspend fun deleteCalendarEvent(accountId: String, id: String)

    /** Observes opaque JSContact cards across the primary and shared JMAP accounts. */
    public fun observeContactCards(): Flow<List<StoredContactCard>>

    /** Observes address book metadata across primary and shared JMAP accounts. */
    public fun observeAddressBooks(): Flow<List<StoredAddressBook>>

    /** Replaces address books belonging only to [accountId]. */
    public suspend fun replaceAddressBooks(
        accountId: String,
        addressBooks: List<StoredAddressBook>,
    )

    /** Replaces contact cards belonging only to [accountId]. */
    public suspend fun replaceContactCards(accountId: String, cards: List<StoredContactCard>)

    /** Inserts or replaces one opaque JSContact card. */
    public suspend fun upsertContactCard(card: StoredContactCard)

    /** Deletes contact cards identified by [ids] under [accountId]. */
    public suspend fun deleteContactCards(accountId: String, ids: Set<String>)

    /** Observes cached FileNodes across primary and shared JMAP accounts. */
    public fun observeFileNodes(): Flow<List<StoredFileNode>>

    /** Atomically replaces the complete visible FileNode snapshot. */
    public suspend fun replaceFileNodes(nodes: List<StoredFileNode>)

    /** Inserts or replaces one cached FileNode. */
    public suspend fun upsertFileNode(node: StoredFileNode)

    /** Deletes FileNodes identified by [ids] under [accountId]. */
    public suspend fun deleteFileNodes(accountId: String, ids: Set<String>)

    /** Observes cached storage quotas. */
    public fun observeFileQuotas(): Flow<List<StoredFileQuota>>

    /** Replaces quota objects belonging only to [accountId]. */
    public suspend fun replaceFileQuotas(accountId: String, quotas: List<StoredFileQuota>)

    /** Closes this account's database connection. */
    public override fun close()
}
