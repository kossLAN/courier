package dev.kosslan.mail.core.data.push

import dev.kosslan.mail.core.jmap.ProtocolException
import java.time.Instant

internal data class PushRegistration(
    val accountId: String,
    val deviceClientId: String,
    val subscriptionId: String?,
    val relayBaseUrl: String,
    val fcmToken: String? = null,
)

internal data class RemotePushSubscription(
    val id: String,
    val deviceClientId: String,
    val expires: Instant?,
    val types: List<String>,
)

internal enum class RelayActivity {
    ACTIVE,
    INACTIVE,
    UNKNOWN,
}

internal interface PushRegistrationStorage {
    suspend fun get(accountId: String): PushRegistration?

    suspend fun all(): List<PushRegistration>

    suspend fun save(registration: PushRegistration)

    suspend fun delete(accountId: String)
}

internal interface PushJmapDataSource {
    suspend fun list(): List<RemotePushSubscription>

    suspend fun create(
        deviceClientId: String,
        url: String,
        types: List<String>,
        expires: Instant,
    ): String

    suspend fun update(id: String, expires: Instant, types: List<String>? = null): Boolean

    suspend fun verify(id: String, verificationCode: String)

    suspend fun destroy(id: String)
}

internal interface PushRelay {
    suspend fun register(
        relayBaseUrl: String,
        deviceClientId: String,
        fcmToken: String,
        accountLabel: String,
    )

    suspend fun activity(relayBaseUrl: String, deviceClientId: String): RelayActivity

    suspend fun awaitVerificationCode(relayBaseUrl: String, deviceClientId: String): String

    suspend fun deregister(relayBaseUrl: String, deviceClientId: String)
}

internal data object UnavailablePushRegistrationStorage : PushRegistrationStorage {
    override suspend fun get(accountId: String): PushRegistration? = null

    override suspend fun all(): List<PushRegistration> = emptyList()

    override suspend fun save(registration: PushRegistration): Unit =
        throw PushStorageException("Push registration storage is unavailable")

    override suspend fun delete(accountId: String) = Unit
}

internal data object UnavailablePushJmapDataSource : PushJmapDataSource {
    override suspend fun list(): List<RemotePushSubscription> =
        throw ProtocolException("Push JMAP data source is unavailable")

    override suspend fun create(
        deviceClientId: String,
        url: String,
        types: List<String>,
        expires: Instant,
    ): String = throw ProtocolException("Push JMAP data source is unavailable")

    override suspend fun update(id: String, expires: Instant, types: List<String>?): Boolean =
        throw ProtocolException("Push JMAP data source is unavailable")

    override suspend fun verify(id: String, verificationCode: String): Unit =
        throw ProtocolException("Push JMAP data source is unavailable")

    override suspend fun destroy(id: String): Unit =
        throw ProtocolException("Push JMAP data source is unavailable")
}

internal data object UnavailablePushRelay : PushRelay {
    override suspend fun register(
        relayBaseUrl: String,
        deviceClientId: String,
        fcmToken: String,
        accountLabel: String,
    ): Unit = throw ProtocolException("Push relay is unavailable")

    override suspend fun activity(relayBaseUrl: String, deviceClientId: String): RelayActivity =
        RelayActivity.UNKNOWN

    override suspend fun awaitVerificationCode(
        relayBaseUrl: String,
        deviceClientId: String,
    ): String = throw ProtocolException("Push relay is unavailable")

    override suspend fun deregister(relayBaseUrl: String, deviceClientId: String): Unit =
        throw ProtocolException("Push relay is unavailable")
}
