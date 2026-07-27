package dev.kosslan.mail.core.data.push

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.common.Clock
import java.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PushRegistrationManagerTest {
    @Test
    fun `reaps our own and relay confirmed dead leftovers keeps live and unverifiable ones`() =
        runTest {
            val remote =
                FakePushJmapDataSource(
                    initial =
                        listOf(
                            subscription("own-old", OUR_DCID),
                            subscription("foreign-dead", DEAD_DCID),
                            subscription("foreign-live", LIVE_DCID),
                            subscription("foreign-unknown", UNKNOWN_DCID),
                        ),
                )
            val relay =
                FakePushRelay(
                    activity =
                        mapOf(
                            DEAD_DCID to RelayActivity.INACTIVE,
                            LIVE_DCID to RelayActivity.ACTIVE,
                            UNKNOWN_DCID to RelayActivity.UNKNOWN,
                        ),
                )
            val storage =
                FakePushRegistrationStorage(
                    PushRegistration(
                        accountId = ACCOUNT_ID,
                        deviceClientId = OUR_DCID,
                        subscriptionId = null,
                        relayBaseUrl = RELAY,
                    ),
                )
            val manager = manager(storage, remote, relay)

            val result = manager.register(ACCOUNT_ID, "Alice", FCM_TOKEN, RELAY)

            assertInstanceOf(AppResult.Success::class.java, result)
            assertTrue(remote.destroyed.containsAll(listOf("own-old", "foreign-dead")))
            assertTrue("foreign-live" !in remote.destroyed)
            assertTrue("foreign-unknown" !in remote.destroyed)
        }

    @Test
    fun `keeps foreign subscriptions when the relay probe is unknown`() = runTest {
        val remote =
            FakePushJmapDataSource(
                initial = listOf(subscription("foreign-x", UNKNOWN_DCID)),
            )
        val relay =
            FakePushRelay(
                activity = mapOf(UNKNOWN_DCID to RelayActivity.UNKNOWN),
            )
        val manager =
            manager(
                storage =
                    FakePushRegistrationStorage(
                        PushRegistration(ACCOUNT_ID, OUR_DCID, null, RELAY),
                    ),
                remote = remote,
                relay = relay,
            )

        manager.register(ACCOUNT_ID, "Alice", FCM_TOKEN, RELAY)

        assertTrue("foreign-x" !in remote.destroyed)
    }

    @Test
    fun `coalesces concurrent setups into a single subscription flow`() = runTest {
        val remote = FakePushJmapDataSource()
        val relay = FakePushRelay()
        val manager =
            manager(
                storage =
                    FakePushRegistrationStorage(
                        PushRegistration(ACCOUNT_ID, OUR_DCID, null, RELAY),
                    ),
                remote = remote,
                relay = relay,
            )

        val results =
            List(3) {
                async { manager.register(ACCOUNT_ID, "Alice", FCM_TOKEN, RELAY) }
            }.awaitAll()

        assertEquals(1, remote.createdCount)
        assertEquals(1, remote.listCount)
        assertEquals(1, relay.registerCount)
        assertEquals(1, relay.verificationCount)
        assertEquals(
            1,
            results
                .map { (it as AppResult.Success).value.subscriptionId }
                .toSet()
                .size,
        )
    }

    @Test
    fun `reuses a stored subscription with more than seven days remaining`() = runTest {
        val existing =
            RemotePushSubscription(
                id = "push-existing",
                deviceClientId = OUR_DCID,
                expires = Instant.ofEpochMilli(NOW + TEN_DAYS_MILLIS),
                types = PUSH_TYPES,
            )
        val remote = FakePushJmapDataSource(initial = listOf(existing))
        val manager =
            manager(
                storage =
                    FakePushRegistrationStorage(
                        PushRegistration(ACCOUNT_ID, OUR_DCID, existing.id, RELAY),
                    ),
                remote = remote,
                relay = FakePushRelay(),
            )

        val result = manager.register(ACCOUNT_ID, "Alice", FCM_TOKEN, RELAY)

        assertEquals("push-existing", (result as AppResult.Success).value.subscriptionId)
        assertEquals(0, remote.createdCount)
        assertEquals(0, remote.updatedCount)
    }

    @Test
    fun `teardown destroys the account subscription relay mapping and local routing`() = runTest {
        val storage =
            FakePushRegistrationStorage(
                PushRegistration(ACCOUNT_ID, OUR_DCID, "push-existing", RELAY),
            )
        val remote =
            FakePushJmapDataSource(
                initial = listOf(subscription("push-existing", OUR_DCID)),
            )
        val relay = FakePushRelay()
        val manager = manager(storage, remote, relay)

        val result = manager.teardown(ACCOUNT_ID)

        assertInstanceOf(AppResult.Success::class.java, result)
        assertEquals(listOf("push-existing"), remote.destroyed)
        assertEquals(listOf(OUR_DCID), relay.deregistered)
        assertEquals(null, storage.get(ACCOUNT_ID))
    }

    @Test
    fun `resolves a persisted device client id back to its account`() = runTest {
        val manager =
            manager(
                FakePushRegistrationStorage(
                    PushRegistration(ACCOUNT_ID, OUR_DCID, "push-existing", RELAY),
                ),
                FakePushJmapDataSource(),
                FakePushRelay(),
            )

        val result = manager.accountIdForDeviceClientId(OUR_DCID)

        assertEquals(ACCOUNT_ID, (result as AppResult.Success).value)
    }

    private fun manager(
        storage: PushRegistrationStorage,
        remote: PushJmapDataSource,
        relay: PushRelay,
    ): PushRegistrationManager = PushRegistrationManager(
        storage = storage,
        remoteForAccount = { remote },
        relay = relay,
        clock = Clock { NOW },
        deviceClientIdFactory = { OUR_DCID },
    )
}

private class FakePushRegistrationStorage(initial: PushRegistration? = null) :
    PushRegistrationStorage {
    private val registrations = mutableMapOf<String, PushRegistration>()

    init {
        initial?.let { registrations[it.accountId] = it }
    }

    override suspend fun get(accountId: String): PushRegistration? = registrations[accountId]

    override suspend fun all(): List<PushRegistration> = registrations.values.toList()

    override suspend fun save(registration: PushRegistration) {
        registrations[registration.accountId] = registration
    }

    override suspend fun delete(accountId: String) {
        registrations.remove(accountId)
    }
}

private class FakePushJmapDataSource(initial: List<RemotePushSubscription> = emptyList()) :
    PushJmapDataSource {
    private val subscriptions = initial.toMutableList()
    val destroyed = mutableListOf<String>()
    var createdCount: Int = 0
    var updatedCount: Int = 0
    var listCount: Int = 0

    override suspend fun list(): List<RemotePushSubscription> {
        listCount += 1
        return subscriptions.toList()
    }

    override suspend fun create(
        deviceClientId: String,
        url: String,
        types: List<String>,
        expires: Instant,
    ): String {
        createdCount += 1
        val id = "created-$createdCount"
        subscriptions += RemotePushSubscription(id, deviceClientId, expires, types)
        return id
    }

    override suspend fun update(id: String, expires: Instant, types: List<String>?): Boolean {
        updatedCount += 1
        return subscriptions.any { it.id == id }
    }

    override suspend fun verify(id: String, verificationCode: String) = Unit

    override suspend fun destroy(id: String) {
        destroyed += id
        subscriptions.removeAll { it.id == id }
    }
}

private class FakePushRelay(private val activity: Map<String, RelayActivity> = emptyMap()) :
    PushRelay {
    var registerCount: Int = 0
    var verificationCount: Int = 0
    val deregistered = mutableListOf<String>()

    override suspend fun register(
        relayBaseUrl: String,
        deviceClientId: String,
        fcmToken: String,
        accountLabel: String,
    ) {
        registerCount += 1
        yield()
    }

    override suspend fun activity(relayBaseUrl: String, deviceClientId: String): RelayActivity =
        activity[deviceClientId] ?: RelayActivity.UNKNOWN

    override suspend fun awaitVerificationCode(
        relayBaseUrl: String,
        deviceClientId: String,
    ): String {
        verificationCount += 1
        return "CODE"
    }

    override suspend fun deregister(relayBaseUrl: String, deviceClientId: String) {
        deregistered += deviceClientId
    }
}

private fun subscription(id: String, deviceClientId: String): RemotePushSubscription =
    RemotePushSubscription(
        id = id,
        deviceClientId = deviceClientId,
        expires = Instant.ofEpochMilli(NOW + TEN_DAYS_MILLIS),
        types = PUSH_TYPES,
    )

private val PUSH_TYPES = listOf("Email", "EmailDelivery", "Mailbox")
private const val ACCOUNT_ID = "account-1"
private const val OUR_DCID = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
private const val DEAD_DCID = "deaddeaddeaddeaddeaddeaddeaddead"
private const val LIVE_DCID = "livelivelivelivelivelivelivelive"
private const val UNKNOWN_DCID = "unknwunknwunknwunknwunknwunknwun"
private const val FCM_TOKEN = "fcm-token-xyz"
private const val RELAY = "https://relay.example.com"
private const val NOW = 1_700_000_000_000L
private const val TEN_DAYS_MILLIS = 10L * 24 * 60 * 60 * 1_000
