package dev.kosslan.mail.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        MailboxEntity::class,
        EmailEntity::class,
        EmailQueryPageEntity::class,
        EmailQueryStateEntity::class,
        EmailBodyEntity::class,
        ThreadEntity::class,
        SyncStateEntity::class,
        OutboxOperationEntity::class,
        DraftEntity::class,
        IdentityEntity::class,
        EmailTemplateEntity::class,
        NotifiedEmailEntity::class,
        CalendarEntity::class,
        CalendarEventEntity::class,
        AddressBookEntity::class,
        ContactCardEntity::class,
        FileNodeEntity::class,
        FileQuotaEntity::class,
    ],
    version = 9,
    exportSchema = true,
)
@Suppress("TooManyFunctions") // Room requires one abstract accessor for every focused DAO.
internal abstract class MailDatabase : RoomDatabase() {
    abstract fun mailboxDao(): MailboxDao

    abstract fun emailQueryDao(): EmailQueryDao

    abstract fun emailContentDao(): EmailContentDao

    abstract fun emailMutationDao(): EmailMutationDao

    abstract fun outboxDao(): OutboxDao

    abstract fun draftDao(): DraftDao

    abstract fun composeReferenceDao(): ComposeReferenceDao

    abstract fun notificationDao(): NotificationDao

    abstract fun calendarDao(): CalendarDao

    abstract fun calendarEventDao(): CalendarEventDao

    abstract fun addressBookDao(): AddressBookDao

    abstract fun contactDao(): ContactDao

    abstract fun fileDao(): FileDao

    companion object {
        fun open(context: Context, name: String): MailDatabase = Room
            .databaseBuilder(context, MailDatabase::class.java, name)
            .addMigrations(
                MIGRATION_1_2,
                MIGRATION_2_3,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_6_7,
                MIGRATION_7_8,
                MIGRATION_8_9,
            )
            .build()

        fun inMemory(context: Context): MailDatabase = Room
            .inMemoryDatabaseBuilder(context, MailDatabase::class.java)
            .build()
    }
}

internal val MIGRATION_8_9: Migration =
    object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `drafts` ADD COLUMN `sourceEmailId` TEXT")
        }
    }

internal val MIGRATION_7_8: Migration =
    object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.createFileNodesTable()
            db.createFileQuotasTable()
        }
    }

private fun SupportSQLiteDatabase.createFileNodesTable() {
    execSQL(
        """
        CREATE TABLE IF NOT EXISTS `file_nodes` (
            `accountId` TEXT NOT NULL,
            `id` TEXT NOT NULL,
            `parentId` TEXT,
            `name` TEXT NOT NULL,
            `type` TEXT NOT NULL,
            `blobId` TEXT,
            `size` INTEGER,
            `created` TEXT,
            `updated` TEXT,
            `myRightsJson` TEXT NOT NULL,
            `shareWithJson` TEXT NOT NULL,
            `isShared` INTEGER NOT NULL,
            `accountName` TEXT,
            PRIMARY KEY(`accountId`, `id`)
        )
        """.trimIndent(),
    )
    execSQL(
        """
        CREATE INDEX IF NOT EXISTS `index_file_nodes_accountId`
        ON `file_nodes` (`accountId`)
        """.trimIndent(),
    )
    execSQL(
        """
        CREATE INDEX IF NOT EXISTS `index_file_nodes_accountId_parentId`
        ON `file_nodes` (`accountId`, `parentId`)
        """.trimIndent(),
    )
    execSQL(
        """
        CREATE INDEX IF NOT EXISTS `index_file_nodes_name`
        ON `file_nodes` (`name`)
        """.trimIndent(),
    )
}

private fun SupportSQLiteDatabase.createFileQuotasTable() {
    execSQL(
        """
        CREATE TABLE IF NOT EXISTS `file_quotas` (
            `accountId` TEXT NOT NULL,
            `id` TEXT NOT NULL,
            `resourceType` TEXT NOT NULL,
            `used` INTEGER NOT NULL,
            `hardLimit` INTEGER,
            `scope` TEXT,
            `name` TEXT,
            `description` TEXT,
            PRIMARY KEY(`accountId`, `id`)
        )
        """.trimIndent(),
    )
    execSQL(
        """
        CREATE INDEX IF NOT EXISTS `index_file_quotas_accountId`
        ON `file_quotas` (`accountId`)
        """.trimIndent(),
    )
}

internal val MIGRATION_6_7: Migration =
    object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `address_books` (
                    `accountId` TEXT NOT NULL,
                    `id` TEXT NOT NULL,
                    `name` TEXT NOT NULL,
                    `description` TEXT,
                    `isDefault` INTEGER NOT NULL,
                    `isSubscribed` INTEGER NOT NULL,
                    `sortOrder` INTEGER NOT NULL,
                    `myRightsJson` TEXT NOT NULL,
                    PRIMARY KEY(`accountId`, `id`)
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE INDEX IF NOT EXISTS `index_address_books_accountId`
                ON `address_books` (`accountId`)
                """.trimIndent(),
            )
        }
    }

internal val MIGRATION_5_6: Migration =
    object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `contact_cards` (
                    `accountId` TEXT NOT NULL,
                    `id` TEXT NOT NULL,
                    `addressBookIdsJson` TEXT NOT NULL,
                    `displayName` TEXT NOT NULL,
                    `sortName` TEXT NOT NULL,
                    `payloadJson` TEXT NOT NULL,
                    PRIMARY KEY(`accountId`, `id`)
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE INDEX IF NOT EXISTS `index_contact_cards_accountId`
                ON `contact_cards` (`accountId`)
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE INDEX IF NOT EXISTS `index_contact_cards_sortName`
                ON `contact_cards` (`sortName`)
                """.trimIndent(),
            )
        }
    }

internal val MIGRATION_4_5: Migration =
    object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `calendars` (
                    `accountId` TEXT NOT NULL,
                    `id` TEXT NOT NULL,
                    `name` TEXT NOT NULL,
                    `description` TEXT,
                    `color` TEXT,
                    `isVisible` INTEGER NOT NULL,
                    `isSubscribed` INTEGER NOT NULL,
                    `isDefault` INTEGER NOT NULL,
                    `sortOrder` INTEGER NOT NULL,
                    `myRightsJson` TEXT NOT NULL,
                    PRIMARY KEY(`accountId`, `id`)
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE INDEX IF NOT EXISTS `index_calendars_accountId`
                ON `calendars` (`accountId`)
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `calendar_events` (
                    `accountId` TEXT NOT NULL,
                    `id` TEXT NOT NULL,
                    `calendarIdsJson` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `start` TEXT NOT NULL,
                    `payloadJson` TEXT NOT NULL,
                    PRIMARY KEY(`accountId`, `id`)
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE INDEX IF NOT EXISTS `index_calendar_events_accountId`
                ON `calendar_events` (`accountId`)
                """.trimIndent(),
            )
        }
    }

internal val MIGRATION_2_3: Migration =
    object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.createDraftsTable()
            db.createIdentitiesTable()
            db.createEmailTemplatesTable()
        }
    }

internal val MIGRATION_3_4: Migration =
    object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `notified_emails` (
                    `emailId` TEXT NOT NULL,
                    `notifiedAtEpochMillis` INTEGER NOT NULL,
                    PRIMARY KEY(`emailId`)
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE INDEX IF NOT EXISTS `index_notified_emails_notifiedAtEpochMillis`
                ON `notified_emails` (`notifiedAtEpochMillis`)
                """.trimIndent(),
            )
        }
    }

private fun SupportSQLiteDatabase.createDraftsTable() {
    execSQL(
        """
        CREATE TABLE IF NOT EXISTS `drafts` (
            `id` TEXT NOT NULL,
            `composeMode` TEXT NOT NULL,
            `bodyFormat` TEXT NOT NULL,
            `identityId` TEXT,
            `fromJson` TEXT,
            `toJson` TEXT NOT NULL,
            `ccJson` TEXT NOT NULL,
            `bccJson` TEXT NOT NULL,
            `subject` TEXT NOT NULL,
            `htmlBody` TEXT,
            `textBody` TEXT NOT NULL,
            `attachmentsJson` TEXT NOT NULL,
            `inReplyTo` TEXT,
            `referenceHeader` TEXT,
            `createdAtEpochMillis` INTEGER NOT NULL,
            `updatedAtEpochMillis` INTEGER NOT NULL,
            `pendingSendAtEpochMillis` INTEGER,
            PRIMARY KEY(`id`)
        )
        """.trimIndent(),
    )
    execSQL(
        """
        CREATE INDEX IF NOT EXISTS `index_drafts_updatedAtEpochMillis`
        ON `drafts` (`updatedAtEpochMillis`)
        """.trimIndent(),
    )
    execSQL(
        """
        CREATE INDEX IF NOT EXISTS `index_drafts_pendingSendAtEpochMillis`
        ON `drafts` (`pendingSendAtEpochMillis`)
        """.trimIndent(),
    )
}

private fun SupportSQLiteDatabase.createIdentitiesTable() {
    execSQL(
        """
        CREATE TABLE IF NOT EXISTS `identities` (
            `id` TEXT NOT NULL,
            `name` TEXT NOT NULL,
            `email` TEXT NOT NULL,
            `replyToJson` TEXT NOT NULL,
            `bccJson` TEXT NOT NULL,
            `textSignature` TEXT,
            `htmlSignature` TEXT,
            `mayDelete` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
        )
        """.trimIndent(),
    )
    execSQL(
        "CREATE INDEX IF NOT EXISTS `index_identities_email` ON `identities` (`email`)",
    )
}

private fun SupportSQLiteDatabase.createEmailTemplatesTable() {
    execSQL(
        """
        CREATE TABLE IF NOT EXISTS `email_templates` (
            `id` TEXT NOT NULL,
            `name` TEXT NOT NULL,
            `subject` TEXT NOT NULL,
            `body` TEXT NOT NULL,
            `category` TEXT NOT NULL,
            `isFavorite` INTEGER NOT NULL,
            `createdAtEpochMillis` INTEGER NOT NULL,
            `updatedAtEpochMillis` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
        )
        """.trimIndent(),
    )
    execSQL(
        "CREATE INDEX IF NOT EXISTS `index_email_templates_name` ON `email_templates` (`name`)",
    )
}

internal val MIGRATION_1_2: Migration =
    object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `outbox_ops` (
                    `id` TEXT NOT NULL,
                    `emailId` TEXT NOT NULL,
                    `kind` TEXT NOT NULL,
                    `valuesJson` TEXT NOT NULL,
                    `createdAtEpochMillis` INTEGER NOT NULL,
                    `attempts` INTEGER NOT NULL,
                    `lastError` TEXT,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_outbox_ops_emailId` ON `outbox_ops` (`emailId`)",
            )
            db.execSQL(
                """
                CREATE INDEX IF NOT EXISTS `index_outbox_ops_createdAtEpochMillis`
                ON `outbox_ops` (`createdAtEpochMillis`)
                """.trimIndent(),
            )
        }
    }
