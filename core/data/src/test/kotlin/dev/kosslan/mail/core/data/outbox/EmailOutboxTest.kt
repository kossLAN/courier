package dev.kosslan.mail.core.data.outbox

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.common.Clock
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class EmailOutboxTest {
    private lateinit var storage: FakeOutboxStorage
    private lateinit var remote: FakeMutationRemote
    private lateinit var connectivity: FakeConnectivity
    private lateinit var outbox: EmailOutbox

    @BeforeEach
    fun setUp() {
        storage = FakeOutboxStorage()
        remote = FakeMutationRemote()
        connectivity = FakeConnectivity()
        outbox =
            EmailOutbox(
                storage = storage,
                remote = remote,
                connectivity = connectivity,
                clock = Clock { 1_000L },
                idFactory = sequenceIdFactory(),
            )
    }

    @Test
    fun `coalesces repeated keyword ops for the same email (last-write-wins)`() = runTest {
        outbox.enqueue(EmailMutation.Keywords("e1", setOf(SEEN)))
        outbox.enqueue(EmailMutation.Keywords("e1", setOf(SEEN, FLAGGED)))

        assertEquals(
            listOf(EmailMutation.Keywords("e1", setOf(SEEN, FLAGGED))),
            storage.entries.map(OutboxEntry::operation),
        )
    }

    @Test
    fun `keeps keyword and mailbox ops for the same email separate`() = runTest {
        outbox.enqueue(EmailMutation.Keywords("e1", setOf(SEEN)))
        outbox.enqueue(EmailMutation.Mailboxes("e1", setOf("archive")))

        assertEquals(2, storage.entries.size)
    }

    @Test
    fun `destroy supersedes pending edits for that email`() = runTest {
        outbox.enqueue(EmailMutation.Keywords("e1", setOf(SEEN)))
        outbox.enqueue(EmailMutation.Mailboxes("e1", setOf("archive")))
        outbox.enqueue(EmailMutation.Destroy("e1"))

        assertEquals(
            listOf(EmailMutation.Destroy("e1")),
            storage.entries.map(OutboxEntry::operation),
        )
    }

    @Test
    fun `ignores further edits once a destroy is queued`() = runTest {
        outbox.enqueue(EmailMutation.Destroy("e1"))
        outbox.enqueue(EmailMutation.Keywords("e1", setOf(SEEN)))

        assertEquals(
            listOf(EmailMutation.Destroy("e1")),
            storage.entries.map(OutboxEntry::operation),
        )
    }

    @Test
    fun `runs immediately when online with an empty queue`() = runTest {
        val result = outbox.applyOrQueue(EmailMutation.Keywords("e1", setOf(SEEN)))

        assertEquals(MutationDelivery.IMMEDIATE, result.successValue())
        assertEquals(listOf(EmailMutation.Keywords("e1", setOf(SEEN))), remote.applied)
        assertTrue(storage.entries.isEmpty())
    }

    @Test
    fun `prefers the supplied online runner over the primitive`() = runTest {
        var ran = false

        outbox.applyOrQueue(EmailMutation.Mailboxes("e1", setOf("archive"))) {
            ran = true
            AppResult.Success(Unit)
        }

        assertTrue(ran)
        assertTrue(remote.applied.isEmpty())
    }

    @Test
    fun `queues instead of running when offline`() = runTest {
        connectivity.online = false

        val result = outbox.applyOrQueue(EmailMutation.Keywords("e1", setOf(SEEN)))

        assertEquals(MutationDelivery.QUEUED, result.successValue())
        assertTrue(remote.applied.isEmpty())
        assertEquals(1, storage.entries.size)
    }

    @Test
    fun `queues a later op for the same email to preserve order`() = runTest {
        connectivity.online = false
        outbox.applyOrQueue(EmailMutation.Mailboxes("e1", setOf("archive")))
        connectivity.online = true

        val result = outbox.applyOrQueue(EmailMutation.Keywords("e1", setOf(SEEN)))

        assertEquals(MutationDelivery.QUEUED, result.successValue())
        assertTrue(remote.applied.isEmpty())
    }

    @Test
    fun `surfaces a non-transient (server) error to the caller`() = runTest {
        remote.nextResult = AppResult.Failure(AppError.Method("forbidden", "403"))

        val result = outbox.applyOrQueue(EmailMutation.Mailboxes("e1", setOf("archive")))

        assertEquals(AppError.Method("forbidden", "403"), result.failureError())
        assertTrue(storage.entries.isEmpty())
    }

    @Test
    fun `queues when the online attempt fails with a connectivity error`() = runTest {
        remote.nextResult = AppResult.Failure(AppError.Network("Network request failed"))

        val result = outbox.applyOrQueue(EmailMutation.Keywords("e1", setOf(SEEN)))

        assertEquals(MutationDelivery.QUEUED, result.successValue())
        assertEquals(1, storage.entries.size)
    }

    @Test
    fun `replays queued ops in order and clears them`() = runTest {
        connectivity.online = false
        outbox.enqueue(EmailMutation.Keywords("e1", setOf(SEEN)))
        outbox.enqueue(EmailMutation.Mailboxes("e2", setOf("trash")))
        outbox.enqueue(EmailMutation.Destroy("e3"))
        connectivity.online = true

        outbox.flush()

        assertEquals(
            listOf(
                EmailMutation.Keywords("e1", setOf(SEEN)),
                EmailMutation.Mailboxes("e2", setOf("trash")),
                EmailMutation.Destroy("e3"),
            ),
            remote.applied,
        )
        assertTrue(storage.entries.isEmpty())
    }

    @Test
    fun `does nothing while offline`() = runTest {
        connectivity.online = false
        outbox.enqueue(EmailMutation.Keywords("e1", setOf(SEEN)))

        outbox.flush()

        assertTrue(remote.applied.isEmpty())
        assertEquals(1, storage.entries.size)
    }

    @Test
    fun `stops and retains the op on a transient failure`() = runTest {
        outbox.enqueue(EmailMutation.Keywords("e1", setOf(SEEN)))
        remote.nextResult = AppResult.Failure(AppError.Network("Network request failed"))

        outbox.flush()

        assertEquals(1, storage.entries.size)
        assertEquals(0, storage.entries.single().attempts)
        assertTrue(storage.entries.single().lastError.orEmpty().contains("Network"))
    }

    @Test
    fun `drops a poison op after repeated server rejections`() = runTest {
        outbox.enqueue(EmailMutation.Keywords("e1", setOf(SEEN)))
        remote.defaultResult = AppResult.Failure(AppError.Method("invalidArguments", "400"))

        repeat(5) { outbox.flush() }

        assertTrue(storage.entries.isEmpty())
    }

    @Test
    fun `flush is single-flight`() = runTest {
        outbox.enqueue(EmailMutation.Keywords("e1", setOf(SEEN)))

        val first = outbox.flush()
        val second = outbox.flush()

        assertFalse(first.skipped)
        assertTrue(second.skipped || storage.entries.isEmpty())
    }
}

private class FakeOutboxStorage : OutboxStorage {
    var entries: List<OutboxEntry> = emptyList()

    override suspend fun read(): List<OutboxEntry> = entries

    override suspend fun replace(entries: List<OutboxEntry>) {
        this.entries = entries
    }
}

private class FakeMutationRemote : MutationRemote {
    val applied = mutableListOf<EmailMutation>()
    var nextResult: AppResult<Unit>? = null
    var defaultResult: AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun apply(operation: EmailMutation): AppResult<Unit> {
        applied += operation
        return nextResult.also { nextResult = null } ?: defaultResult
    }
}

private class FakeConnectivity : Connectivity {
    var online: Boolean = true

    override fun isOnline(): Boolean = online
}

private fun sequenceIdFactory(): () -> String {
    var next = 0
    return { "op-${next++}" }
}

private const val SEEN = "\$seen"
private const val FLAGGED = "\$flagged"

private fun <Value> AppResult<Value>.successValue(): Value {
    assertTrue(this is AppResult.Success)
    return (this as AppResult.Success).value
}

private fun AppResult<*>.failureError(): AppError {
    assertTrue(this is AppResult.Failure)
    return (this as AppResult.Failure).error
}
