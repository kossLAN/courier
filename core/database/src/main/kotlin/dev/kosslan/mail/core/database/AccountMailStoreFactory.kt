package dev.kosslan.mail.core.database

import android.content.Context
import java.security.MessageDigest

/** Opens and removes per-account mail stores. */
public interface AccountMailStoreFactory {
    /** Opens the store belonging to [accountId]. The caller owns the returned handle. */
    public fun open(accountId: String): AccountMailStore

    /** Deletes the database belonging to [accountId] after all handles have been closed. */
    public fun delete(accountId: String): Boolean
}

/** Room-backed implementation that creates exactly one database file per account. */
public class RoomAccountMailStoreFactory(context: Context) : AccountMailStoreFactory {
    private val applicationContext: Context = context.applicationContext

    public override fun open(accountId: String): AccountMailStore = RoomAccountMailStore(
        MailDatabase.open(
            context = applicationContext,
            name = accountDatabaseName(accountId),
        ),
    )

    public override fun delete(accountId: String): Boolean {
        val name = accountDatabaseName(accountId)
        return name !in applicationContext.databaseList() ||
            applicationContext.deleteDatabase(name)
    }
}

/** Returns the opaque, stable database filename assigned to [accountId]. */
public fun accountDatabaseName(accountId: String): String {
    val digest =
        MessageDigest
            .getInstance("SHA-256")
            .digest(accountId.toByteArray(Charsets.UTF_8))
            .joinToString(separator = "") { byte -> "%02x".format(byte) }
    return "mail_$digest.db"
}
