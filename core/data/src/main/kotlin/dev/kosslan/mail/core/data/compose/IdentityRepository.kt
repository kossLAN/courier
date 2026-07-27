package dev.kosslan.mail.core.data.compose

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.mail.mailResult
import dev.kosslan.mail.core.model.MailIdentity
import kotlinx.coroutines.flow.Flow

/** Offline-first submission identity cache and mutation boundary. */
public interface IdentityRepository {
    /** Cached identities available to compose UI while offline. */
    public val identities: Flow<List<MailIdentity>>

    /** Refreshes the complete cached identity snapshot. */
    public suspend fun refresh(): AppResult<Unit>

    /** Creates an identity and adds the server result to the cache. */
    public suspend fun create(identity: MailIdentity): AppResult<MailIdentity>

    /** Updates an identity and its cached representation. */
    public suspend fun update(identity: MailIdentity): AppResult<Unit>

    /** Deletes a mutable identity and removes it from the cache. */
    public suspend fun delete(id: String): AppResult<Unit>
}

internal class DefaultIdentityRepository(
    private val storage: IdentityStorage,
    private val remote: IdentityRemoteDataSource,
) : IdentityRepository {
    override val identities: Flow<List<MailIdentity>> = storage.identities

    override suspend fun refresh(): AppResult<Unit> = mailResult {
        storage.replace(remote.get())
    }

    override suspend fun create(identity: MailIdentity): AppResult<MailIdentity> =
        when (val result = mailResult { remote.create(identity) }) {
            is AppResult.Failure -> result

            is AppResult.Success -> {
                val created = result.value
                storage.replace(storage.current().filterNot { it.id == created.id } + created)
                result
            }
        }

    override suspend fun update(identity: MailIdentity): AppResult<Unit> =
        when (val result = mailResult { remote.update(identity) }) {
            is AppResult.Failure -> result

            is AppResult.Success -> {
                storage.replace(
                    storage.current().map { cached ->
                        if (cached.id == identity.id) identity else cached
                    },
                )
                result
            }
        }

    override suspend fun delete(id: String): AppResult<Unit> =
        when (val result = mailResult { remote.delete(id) }) {
            is AppResult.Failure -> result

            is AppResult.Success -> {
                storage.replace(storage.current().filterNot { it.id == id })
                result
            }
        }
}
