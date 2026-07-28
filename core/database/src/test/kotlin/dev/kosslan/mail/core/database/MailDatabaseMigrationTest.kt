package dev.kosslan.mail.core.database

import android.content.Context
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MailDatabaseMigrationTest {
    @get:Rule
    val helper =
        MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(),
            MailDatabase::class.java,
            emptyList(),
            FrameworkSQLiteOpenHelperFactory(),
        )

    @After
    fun tearDown() {
        ApplicationProvider
            .getApplicationContext<Context>()
            .deleteDatabase(TEST_DATABASE)
    }

    @Test
    fun `migration 1 to 2 preserves cache and creates durable outbox`() {
        helper.createDatabase(TEST_DATABASE, 1).use { database ->
            database.execSQL(
                "INSERT INTO sync_state (collection, state) VALUES ('Email', 'state-1')",
            )
        }

        helper
            .runMigrationsAndValidate(TEST_DATABASE, 2, true, MIGRATION_1_2)
            .use { database ->
                database
                    .query("SELECT state FROM sync_state WHERE collection = 'Email'")
                    .use { cursor ->
                        cursor.moveToFirst()
                        assertEquals("state-1", cursor.getString(0))
                    }
                database.execSQL(
                    """
                    INSERT INTO outbox_ops (
                        id, emailId, kind, valuesJson, createdAtEpochMillis, attempts, lastError
                    ) VALUES ('op-1', 'e1', 'KEYWORDS', '["${'$'}seen"]', 100, 0, NULL)
                    """.trimIndent(),
                )
                database.query("SELECT COUNT(*) FROM outbox_ops").use { cursor ->
                    cursor.moveToFirst()
                    assertEquals(1, cursor.getInt(0))
                }
            }
    }

    @Test
    fun `migration 2 to 3 preserves durable outbox and creates compose user data`() {
        helper.createDatabase(TEST_DATABASE, 2).use { database ->
            database.execSQL(
                """
                INSERT INTO outbox_ops (
                    id, emailId, kind, valuesJson, createdAtEpochMillis, attempts, lastError
                ) VALUES ('op-1', 'e1', 'KEYWORDS', '["${'$'}seen"]', 100, 0, NULL)
                """.trimIndent(),
            )
        }

        helper
            .runMigrationsAndValidate(TEST_DATABASE, 3, true, MIGRATION_2_3)
            .use { database ->
                database.query("SELECT COUNT(*) FROM outbox_ops").use { cursor ->
                    cursor.moveToFirst()
                    assertEquals(1, cursor.getInt(0))
                }
                database.execSQL(
                    """
                    INSERT INTO drafts (
                        id, composeMode, bodyFormat, identityId, fromJson, toJson, ccJson,
                        bccJson, subject, htmlBody, textBody, attachmentsJson, inReplyTo,
                        referenceHeader, createdAtEpochMillis, updatedAtEpochMillis,
                        pendingSendAtEpochMillis
                    ) VALUES (
                        'draft-1', 'NEW', 'RICH_TEXT', NULL, NULL, '[]', '[]', '[]',
                        'Subject', '<p>Body</p>', 'Body', '[]', NULL, NULL, 100, 200, NULL
                    )
                    """.trimIndent(),
                )
                database.query("SELECT subject FROM drafts WHERE id = 'draft-1'").use { cursor ->
                    cursor.moveToFirst()
                    assertEquals("Subject", cursor.getString(0))
                }
            }
    }

    @Test
    fun `migration 3 to 4 preserves drafts and creates notification dedupe`() {
        helper.createDatabase(TEST_DATABASE, 3).use { database ->
            database.execSQL(
                """
                INSERT INTO drafts (
                    id, composeMode, bodyFormat, identityId, fromJson, toJson, ccJson,
                    bccJson, subject, htmlBody, textBody, attachmentsJson, inReplyTo,
                    referenceHeader, createdAtEpochMillis, updatedAtEpochMillis,
                    pendingSendAtEpochMillis
                ) VALUES (
                    'draft-1', 'NEW', 'RICH_TEXT', NULL, NULL, '[]', '[]', '[]',
                    'Subject', '<p>Body</p>', 'Body', '[]', NULL, NULL, 100, 200, NULL
                )
                """.trimIndent(),
            )
        }

        helper
            .runMigrationsAndValidate(TEST_DATABASE, 4, true, MIGRATION_3_4)
            .use { database ->
                database.query("SELECT subject FROM drafts WHERE id = 'draft-1'").use { cursor ->
                    cursor.moveToFirst()
                    assertEquals("Subject", cursor.getString(0))
                }
                database.execSQL(
                    """
                    INSERT INTO notified_emails (emailId, notifiedAtEpochMillis)
                    VALUES ('email-1', 100)
                    """.trimIndent(),
                )
                database.query("SELECT COUNT(*) FROM notified_emails").use { cursor ->
                    cursor.moveToFirst()
                    assertEquals(1, cursor.getInt(0))
                }
            }
    }

    @Test
    fun `migration 4 to 5 preserves user data and creates calendar cache`() {
        helper.createDatabase(TEST_DATABASE, 4).use { database ->
            database.execSQL(
                """
                INSERT INTO drafts (
                    id, composeMode, bodyFormat, identityId, fromJson, toJson, ccJson,
                    bccJson, subject, htmlBody, textBody, attachmentsJson, inReplyTo,
                    referenceHeader, createdAtEpochMillis, updatedAtEpochMillis,
                    pendingSendAtEpochMillis
                ) VALUES (
                    'draft-1', 'NEW', 'RICH_TEXT', NULL, NULL, '[]', '[]', '[]',
                    'Still here', '<p>Body</p>', 'Body', '[]', NULL, NULL, 100, 200, NULL
                )
                """.trimIndent(),
            )
        }

        helper
            .runMigrationsAndValidate(TEST_DATABASE, 5, true, MIGRATION_4_5)
            .use { database ->
                database.query("SELECT subject FROM drafts WHERE id = 'draft-1'").use { cursor ->
                    cursor.moveToFirst()
                    assertEquals("Still here", cursor.getString(0))
                }
                database.execSQL(
                    """
                    INSERT INTO calendars (
                        accountId, id, name, description, color, isVisible,
                        isSubscribed, isDefault, sortOrder, myRightsJson
                    ) VALUES (
                        'acc-1', 'cal-1', 'Personal', NULL, '#3b82f6',
                        1, 1, 1, 0, '{}'
                    )
                    """.trimIndent(),
                )
                database.execSQL(
                    """
                    INSERT INTO calendar_events (
                        accountId, id, calendarIdsJson, title, start, payloadJson
                    ) VALUES (
                        'acc-1', 'ev-1', '["cal-1"]', 'Meeting',
                        '2026-07-23T10:00:00', '{"id":"ev-1"}'
                    )
                    """.trimIndent(),
                )
                database.query("SELECT COUNT(*) FROM calendar_events").use { cursor ->
                    cursor.moveToFirst()
                    assertEquals(1, cursor.getInt(0))
                }
            }
    }

    @Test
    fun `migration 5 to 6 preserves calendar cache and creates contact card cache`() {
        helper.createDatabase(TEST_DATABASE, 5).use { database ->
            database.execSQL(
                """
                INSERT INTO calendars (
                    accountId, id, name, description, color, isVisible,
                    isSubscribed, isDefault, sortOrder, myRightsJson
                ) VALUES (
                    'acc-1', 'cal-1', 'Personal', NULL, '#3b82f6',
                    1, 1, 1, 0, '{}'
                )
                """.trimIndent(),
            )
        }

        helper
            .runMigrationsAndValidate(TEST_DATABASE, 6, true, MIGRATION_5_6)
            .use { database ->
                database.query("SELECT name FROM calendars WHERE id = 'cal-1'").use { cursor ->
                    cursor.moveToFirst()
                    assertEquals("Personal", cursor.getString(0))
                }
                database.execSQL(
                    """
                    INSERT INTO contact_cards (
                        accountId, id, addressBookIdsJson, displayName, sortName, payloadJson
                    ) VALUES (
                        'acc-1', 'contact-1', '["book-1"]',
                        'Ada Lovelace', 'Lovelace Ada',
                        '{"id":"contact-1","anniversaries":{}}'
                    )
                    """.trimIndent(),
                )
                database.query("SELECT COUNT(*) FROM contact_cards").use { cursor ->
                    cursor.moveToFirst()
                    assertEquals(1, cursor.getInt(0))
                }
            }
    }

    @Test
    fun `migration 6 to 7 preserves contact cards and creates address book cache`() {
        helper.createDatabase(TEST_DATABASE, 6).use { database ->
            database.execSQL(
                """
                INSERT INTO contact_cards (
                    accountId, id, addressBookIdsJson, displayName, sortName, payloadJson
                ) VALUES (
                    'acc-1', 'contact-1', '["book-1"]',
                    'Ada Lovelace', 'Lovelace Ada', '{"id":"contact-1"}'
                )
                """.trimIndent(),
            )
        }

        helper
            .runMigrationsAndValidate(TEST_DATABASE, 7, true, MIGRATION_6_7)
            .use { database ->
                database.query("SELECT displayName FROM contact_cards WHERE id = 'contact-1'")
                    .use { cursor ->
                        cursor.moveToFirst()
                        assertEquals("Ada Lovelace", cursor.getString(0))
                    }
                database.execSQL(
                    """
                    INSERT INTO address_books (
                        accountId, id, name, description, isDefault,
                        isSubscribed, sortOrder, myRightsJson
                    ) VALUES (
                        'acc-1', 'book-1', 'Personal', NULL, 1, 1, 0, '{}'
                    )
                    """.trimIndent(),
                )
                database.query("SELECT COUNT(*) FROM address_books").use { cursor ->
                    cursor.moveToFirst()
                    assertEquals(1, cursor.getInt(0))
                }
            }
    }

    @Test
    fun `migration 7 to 8 preserves address books and creates file caches`() {
        helper.createDatabase(TEST_DATABASE, 7).use { database ->
            database.execSQL(
                """
                INSERT INTO address_books (
                    accountId, id, name, description, isDefault,
                    isSubscribed, sortOrder, myRightsJson
                ) VALUES (
                    'acc-1', 'book-1', 'Personal', NULL, 1, 1, 0, '{}'
                )
                """.trimIndent(),
            )
        }

        helper
            .runMigrationsAndValidate(TEST_DATABASE, 8, true, MIGRATION_7_8)
            .use { database ->
                database.query("SELECT name FROM address_books WHERE id = 'book-1'")
                    .use { cursor ->
                        cursor.moveToFirst()
                        assertEquals("Personal", cursor.getString(0))
                    }
                database.execSQL(
                    """
                    INSERT INTO file_nodes (
                        accountId, id, parentId, name, type, blobId, size,
                        created, updated, myRightsJson, shareWithJson, isShared, accountName
                    ) VALUES (
                        'acc-1', 'folder-1', NULL, 'Docs', 'application/octet-stream',
                        NULL, NULL, NULL, NULL, '{}', '{}', 0, 'Me'
                    )
                    """.trimIndent(),
                )
                database.execSQL(
                    """
                    INSERT INTO file_quotas (
                        accountId, id, resourceType, used, hardLimit,
                        scope, name, description
                    ) VALUES (
                        'acc-1', 'quota-1', 'octets', 128, 1024,
                        'account', 'Storage', NULL
                    )
                    """.trimIndent(),
                )
                database.query("SELECT COUNT(*) FROM file_nodes").use { cursor ->
                    cursor.moveToFirst()
                    assertEquals(1, cursor.getInt(0))
                }
                database.query("SELECT COUNT(*) FROM file_quotas").use { cursor ->
                    cursor.moveToFirst()
                    assertEquals(1, cursor.getInt(0))
                }
            }
    }

    @Test
    fun `migration 8 to 9 preserves drafts and adds the source email column`() {
        helper.createDatabase(TEST_DATABASE, 8).use { database ->
            database.execSQL(
                """
                INSERT INTO drafts (
                    id, composeMode, bodyFormat, identityId, fromJson, toJson,
                    ccJson, bccJson, subject, htmlBody, textBody, attachmentsJson,
                    inReplyTo, referenceHeader, createdAtEpochMillis,
                    updatedAtEpochMillis, pendingSendAtEpochMillis
                ) VALUES (
                    'draft-1', 'NEW', 'RICH_TEXT', NULL, NULL, '[]',
                    '[]', '[]', 'Subject', NULL, 'Body', '[]',
                    NULL, NULL, 100, 100, NULL
                )
                """.trimIndent(),
            )
        }

        helper
            .runMigrationsAndValidate(TEST_DATABASE, 9, true, MIGRATION_8_9)
            .use { database ->
                database
                    .query("SELECT subject, sourceEmailId FROM drafts WHERE id = 'draft-1'")
                    .use { cursor ->
                        cursor.moveToFirst()
                        assertEquals("Subject", cursor.getString(0))
                        assertEquals(true, cursor.isNull(1))
                    }
                database.execSQL(
                    "UPDATE drafts SET sourceEmailId = 'email-1' WHERE id = 'draft-1'",
                )
                database.query("SELECT sourceEmailId FROM drafts WHERE id = 'draft-1'")
                    .use { cursor ->
                        cursor.moveToFirst()
                        assertEquals("email-1", cursor.getString(0))
                    }
            }
    }
}

private const val TEST_DATABASE = "mail-migration-test"
