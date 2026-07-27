package dev.kosslan.mail.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
internal abstract class ComposeReferenceDao {
    @Query("SELECT * FROM identities ORDER BY name COLLATE NOCASE ASC, email ASC, id ASC")
    abstract fun observeIdentities(): Flow<List<IdentityEntity>>

    @Query("DELETE FROM identities")
    protected abstract suspend fun deleteIdentities()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun insertIdentities(identities: List<IdentityEntity>)

    @Transaction
    open suspend fun replaceIdentities(identities: List<IdentityEntity>) {
        deleteIdentities()
        insertIdentities(identities)
    }

    @Query(
        """
        SELECT * FROM email_templates
        ORDER BY isFavorite DESC, name COLLATE NOCASE ASC, id ASC
        """,
    )
    abstract fun observeEmailTemplates(): Flow<List<EmailTemplateEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertEmailTemplate(template: EmailTemplateEntity)

    @Query("DELETE FROM email_templates WHERE id = :id")
    abstract suspend fun deleteEmailTemplate(id: String)
}
