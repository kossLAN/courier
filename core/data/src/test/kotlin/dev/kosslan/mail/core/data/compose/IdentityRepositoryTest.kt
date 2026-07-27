package dev.kosslan.mail.core.data.compose

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.model.EmailAddress
import dev.kosslan.mail.core.model.MailIdentity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class IdentityRepositoryTest {
    @Test
    fun `refresh caches submission identities for offline compose`() = runTest {
        val identity = identity("identity-1")
        val storage = FakeIdentityStorage()
        val repository = DefaultIdentityRepository(storage, FakeIdentityRemote(listOf(identity)))

        val result = repository.refresh()

        assertEquals(AppResult.Success(Unit), result)
        assertEquals(listOf(identity), repository.identities.first())
    }

    @Test
    fun `identity mutations update the cached snapshot`() = runTest {
        val original = identity("identity-1")
        val storage = FakeIdentityStorage(listOf(original))
        val remote = FakeIdentityRemote(listOf(original))
        val repository = DefaultIdentityRepository(storage, remote)
        val created = identity("identity-2").copy(name = "Work")

        repository.create(created)
        repository.update(created.copy(name = "Work updated"))
        repository.delete(original.id)

        assertEquals(listOf("identity-2"), repository.identities.first().map(MailIdentity::id))
        assertEquals("Work updated", repository.identities.first().single().name)
    }
}

private class FakeIdentityStorage(initial: List<MailIdentity> = emptyList()) : IdentityStorage {
    private val state = MutableStateFlow(initial)

    override val identities: Flow<List<MailIdentity>> = state

    override suspend fun current(): List<MailIdentity> = state.value

    override suspend fun replace(identities: List<MailIdentity>) {
        state.value = identities
    }
}

private class FakeIdentityRemote(initial: List<MailIdentity>) : IdentityRemoteDataSource {
    private val identities = initial.associateByTo(mutableMapOf(), MailIdentity::id)

    override suspend fun get(): List<MailIdentity> = identities.values.toList()

    override suspend fun create(identity: MailIdentity): MailIdentity {
        identities[identity.id] = identity
        return identity
    }

    override suspend fun update(identity: MailIdentity) {
        identities[identity.id] = identity
    }

    override suspend fun delete(id: String) {
        identities.remove(id)
    }
}

private fun identity(id: String): MailIdentity = MailIdentity(
    id = id,
    name = "Alice",
    email = "alice@example.com",
    replyTo = listOf(EmailAddress("Replies", "reply@example.com")),
    htmlSignature = "<p>Alice</p>",
    mayDelete = true,
)
