package dev.kosslan.mail.core.database

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

@Suppress("TooManyFunctions") // Thin adapter over focused Room DAOs.
internal class RoomAccountMailStore(private val database: MailDatabase) : AccountMailStore {
    private val mailboxDao = database.mailboxDao()
    private val emailQueryDao = database.emailQueryDao()
    private val emailContentDao = database.emailContentDao()
    private val emailMutationDao = database.emailMutationDao()
    private val outboxDao = database.outboxDao()
    private val draftDao = database.draftDao()
    private val composeReferenceDao = database.composeReferenceDao()
    private val notificationDao = database.notificationDao()
    private val calendarDao = database.calendarDao()
    private val calendarEventDao = database.calendarEventDao()
    private val addressBookDao = database.addressBookDao()
    private val contactDao = database.contactDao()
    private val fileDao = database.fileDao()

    override fun observeMailboxes(): Flow<List<StoredMailbox>> =
        mailboxDao.observeAll().map { mailboxes -> mailboxes.map(MailboxEntity::toStored) }

    override suspend fun replaceMailboxes(mailboxes: List<StoredMailbox>) {
        mailboxDao.replaceAll(mailboxes.map(StoredMailbox::toEntity))
    }

    override fun observeEmailPage(mailboxId: String): Flow<StoredEmailPage> = combine(
        emailQueryDao.observeRows(mailboxId),
        emailQueryDao.observeState(mailboxId),
    ) { rows, state ->
        StoredEmailPage(
            emails = rows.map { row -> row.email.toStored() },
            queryState = state?.queryState.orEmpty(),
            total = state?.total ?: 0,
        )
    }

    override suspend fun replaceEmailPage(
        mailboxId: String,
        position: Int,
        emails: List<StoredEmail>,
        queryState: String,
        total: Int,
    ) {
        emailQueryDao.replacePage(
            mailboxId = mailboxId,
            position = position,
            emails = emails.map(StoredEmail::toEntity),
            queryState = queryState,
            total = total,
        )
    }

    override suspend fun email(id: String): StoredEmail? = emailContentDao.email(id)?.toStored()

    override suspend fun emailMutationSnapshot(emailId: String): StoredEmailMutationSnapshot? =
        emailMutationDao.snapshot(emailId)?.toStored()

    override suspend fun restoreEmailMutation(snapshot: StoredEmailMutationSnapshot) {
        emailMutationDao.restore(snapshot.toEntity())
    }

    override suspend fun upsertEmailBody(body: StoredEmailBody) {
        emailContentDao.upsertEmailBody(body.toEntity())
    }

    override suspend fun emailBody(emailId: String): StoredEmailBody? =
        emailContentDao.emailBody(emailId)?.toStored()

    override suspend fun emailBodyCacheEntries(): List<StoredEmailBodyCacheEntry> =
        emailContentDao.emailBodyCacheEntries().map(EmailBodyCacheRow::toStored)

    override suspend fun deleteEmailBody(emailId: String) {
        emailContentDao.deleteEmailBody(emailId)
    }

    override suspend fun upsertThread(thread: StoredThread) {
        emailContentDao.upsertThread(thread.toEntity())
    }

    override suspend fun thread(id: String): StoredThread? = emailContentDao.thread(id)?.toStored()

    override suspend fun updateEmailKeywords(emailId: String, keywords: Set<String>) {
        emailMutationDao.updateKeywords(emailId, org.json.JSONArray(keywords).toString())
    }

    override suspend fun updateEmailMailboxes(emailId: String, mailboxIds: Set<String>) {
        emailMutationDao.updateMailboxes(emailId, mailboxIds)
    }

    override suspend fun destroyEmail(emailId: String) {
        emailMutationDao.destroy(emailId)
    }

    override suspend fun syncState(collection: String): String? =
        emailMutationDao.syncState(collection)

    override suspend fun setSyncState(collection: String, state: String) {
        emailMutationDao.setSyncState(collection, state)
    }

    override suspend fun outboxOperations(): List<StoredOutboxOperation> =
        outboxDao.all().map(OutboxOperationEntity::toStored)

    override suspend fun replaceOutboxOperations(operations: List<StoredOutboxOperation>) {
        outboxDao.replace(operations.map(StoredOutboxOperation::toEntity))
    }

    override fun observeOutboxCount(): Flow<Int> = outboxDao.observeCount()

    override fun observeDrafts(): Flow<List<StoredDraft>> =
        draftDao.observeAll().map { drafts -> drafts.map(DraftEntity::toStored) }

    override suspend fun draft(id: String): StoredDraft? = draftDao.draft(id)?.toStored()

    override suspend fun pendingDrafts(): List<StoredDraft> =
        draftDao.pending().map(DraftEntity::toStored)

    override suspend fun upsertDraft(draft: StoredDraft) {
        draftDao.upsert(draft.toEntity())
    }

    override suspend fun deleteDraft(id: String) {
        draftDao.delete(id)
    }

    override fun observeIdentities(): Flow<List<StoredIdentity>> = composeReferenceDao
        .observeIdentities()
        .map { identities -> identities.map(IdentityEntity::toStored) }

    override suspend fun replaceIdentities(identities: List<StoredIdentity>) {
        composeReferenceDao.replaceIdentities(identities.map(StoredIdentity::toEntity))
    }

    override fun observeEmailTemplates(): Flow<List<StoredEmailTemplate>> = composeReferenceDao
        .observeEmailTemplates()
        .map { templates -> templates.map(EmailTemplateEntity::toStored) }

    override suspend fun upsertEmailTemplate(template: StoredEmailTemplate) {
        composeReferenceDao.upsertEmailTemplate(template.toEntity())
    }

    override suspend fun deleteEmailTemplate(id: String) {
        composeReferenceDao.deleteEmailTemplate(id)
    }

    override suspend fun markEmailNotified(emailId: String, notifiedAtEpochMillis: Long): Boolean =
        notificationDao.insert(NotifiedEmailEntity(emailId, notifiedAtEpochMillis)) !=
            INSERT_CONFLICT

    override suspend fun pruneNotifiedEmails(beforeEpochMillis: Long) {
        notificationDao.prune(beforeEpochMillis)
    }

    override fun observeCalendars(): Flow<List<StoredCalendar>> =
        calendarDao.observeCalendars().map { calendars -> calendars.map(CalendarEntity::toStored) }

    override suspend fun replaceCalendars(accountId: String, calendars: List<StoredCalendar>) {
        require(calendars.all { it.accountId == accountId }) {
            "Calendar ownership must match the replaced account"
        }
        calendarDao.replaceCalendars(accountId, calendars.map(StoredCalendar::toEntity))
    }

    override fun observeCalendarEvents(): Flow<List<StoredCalendarEvent>> =
        calendarEventDao.observeEvents().map { events ->
            events.map(CalendarEventEntity::toStored)
        }

    override suspend fun calendarEvent(accountId: String, id: String): StoredCalendarEvent? =
        calendarEventDao.event(accountId, id)?.toStored()

    override suspend fun replaceCalendarEvents(
        accountId: String,
        events: List<StoredCalendarEvent>,
    ) {
        require(events.all { it.accountId == accountId }) {
            "Calendar event ownership must match the replaced account"
        }
        calendarEventDao.replaceEvents(accountId, events.map(StoredCalendarEvent::toEntity))
    }

    override suspend fun upsertCalendarEvent(event: StoredCalendarEvent) {
        calendarEventDao.upsertEvent(event.toEntity())
    }

    override suspend fun deleteCalendarEvent(accountId: String, id: String) {
        calendarEventDao.deleteEvent(accountId, id)
    }

    override fun observeContactCards(): Flow<List<StoredContactCard>> =
        contactDao.observeCards().map { cards -> cards.map(ContactCardEntity::toStored) }

    override fun observeAddressBooks(): Flow<List<StoredAddressBook>> =
        addressBookDao.observeAll().map { addressBooks ->
            addressBooks.map(AddressBookEntity::toStored)
        }

    override suspend fun replaceAddressBooks(
        accountId: String,
        addressBooks: List<StoredAddressBook>,
    ) {
        require(addressBooks.all { it.accountId == accountId }) {
            "Address book ownership must match the replaced account"
        }
        addressBookDao.replace(accountId, addressBooks.map(StoredAddressBook::toEntity))
    }

    override suspend fun replaceContactCards(accountId: String, cards: List<StoredContactCard>) {
        require(cards.all { it.accountId == accountId }) {
            "Contact ownership must match the replaced account"
        }
        contactDao.replaceCards(accountId, cards.map(StoredContactCard::toEntity))
    }

    override suspend fun upsertContactCard(card: StoredContactCard) {
        contactDao.upsertCard(card.toEntity())
    }

    override suspend fun deleteContactCards(accountId: String, ids: Set<String>) {
        contactDao.deleteCards(accountId, ids)
    }

    override fun observeFileNodes(): Flow<List<StoredFileNode>> =
        fileDao.observeNodes().map { nodes -> nodes.map(FileNodeEntity::toStored) }

    override suspend fun replaceFileNodes(nodes: List<StoredFileNode>) {
        fileDao.replaceAllNodes(nodes.map(StoredFileNode::toEntity))
    }

    override suspend fun upsertFileNode(node: StoredFileNode) {
        fileDao.upsertNode(node.toEntity())
    }

    override suspend fun deleteFileNodes(accountId: String, ids: Set<String>) {
        fileDao.deleteNodes(accountId, ids)
    }

    override fun observeFileQuotas(): Flow<List<StoredFileQuota>> =
        fileDao.observeQuotas().map { quotas -> quotas.map(FileQuotaEntity::toStored) }

    override suspend fun replaceFileQuotas(accountId: String, quotas: List<StoredFileQuota>) {
        require(quotas.all { it.accountId == accountId }) {
            "File quota ownership must match the replaced account"
        }
        fileDao.replaceQuotas(accountId, quotas.map(StoredFileQuota::toEntity))
    }

    override fun close() {
        database.close()
    }
}

private const val INSERT_CONFLICT = -1L

private fun EmailMutationSnapshotEntity.toStored(): StoredEmailMutationSnapshot =
    StoredEmailMutationSnapshot(
        email = email.toStored(),
        body = body?.toStored(),
        queryMemberships =
            queryMemberships.map { membership ->
                StoredEmailQueryMembership(
                    mailboxId = membership.mailboxId,
                    ordinal = membership.ordinal,
                    queryState = membership.queryState,
                    total = membership.total,
                )
            },
    )

private fun StoredEmailMutationSnapshot.toEntity(): EmailMutationSnapshotEntity =
    EmailMutationSnapshotEntity(
        email = email.toEntity(),
        body = body?.toEntity(),
        queryMemberships =
            queryMemberships.map { membership ->
                EmailQueryPageEntity(
                    mailboxId = membership.mailboxId,
                    emailId = email.id,
                    ordinal = membership.ordinal,
                    queryState = membership.queryState,
                    total = membership.total,
                )
            },
    )
