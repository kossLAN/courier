package dev.kosslan.mail.core.data.push

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.datastore.PushRegistrationStore
import dev.kosslan.mail.core.datastore.StoredPushRegistration
import dev.kosslan.mail.core.jmap.PushApi
import java.time.OffsetDateTime

internal class PersistentPushRegistrationStorage(private val store: PushRegistrationStore) :
    PushRegistrationStorage {
    override suspend fun get(accountId: String): PushRegistration? =
        store.get(accountId).storageValue()?.toDomain()

    override suspend fun all(): List<PushRegistration> =
        store.all().storageValue().map(StoredPushRegistration::toDomain)

    override suspend fun save(registration: PushRegistration) {
        store.save(registration.toStored()).storageValue()
    }

    override suspend fun delete(accountId: String) {
        store.delete(accountId).storageValue()
    }
}

internal class JmapPushDataSource(private val api: PushApi) : PushJmapDataSource {
    override suspend fun list(): List<RemotePushSubscription> =
        api.listSubscriptions().map { subscription ->
            RemotePushSubscription(
                id = subscription.id,
                deviceClientId = subscription.deviceClientId,
                expires = subscription.expires?.let { OffsetDateTime.parse(it).toInstant() },
                types = subscription.types,
            )
        }

    override suspend fun create(
        deviceClientId: String,
        url: String,
        types: List<String>,
        expires: java.time.Instant,
    ): String = api.createSubscription(
        deviceClientId = deviceClientId,
        url = url,
        types = types,
        expires = expires.toString(),
    )

    override suspend fun update(
        id: String,
        expires: java.time.Instant,
        types: List<String>?,
    ): Boolean = api.updateSubscription(id, expires.toString(), types)

    override suspend fun verify(id: String, verificationCode: String) {
        api.verifySubscription(id, verificationCode)
    }

    override suspend fun destroy(id: String) {
        api.destroySubscription(id)
    }
}

internal class PushStorageException(message: String?) : IllegalStateException(message)

private fun PushRegistration.toStored(): StoredPushRegistration = StoredPushRegistration(
    accountId = accountId,
    deviceClientId = deviceClientId,
    subscriptionId = subscriptionId,
    relayBaseUrl = relayBaseUrl,
    fcmToken = fcmToken,
)

private fun StoredPushRegistration.toDomain(): PushRegistration = PushRegistration(
    accountId = accountId,
    deviceClientId = deviceClientId,
    subscriptionId = subscriptionId,
    relayBaseUrl = relayBaseUrl,
    fcmToken = fcmToken,
)

private fun <Value> AppResult<Value>.storageValue(): Value = when (this) {
    is AppResult.Success -> value
    is AppResult.Failure -> throw PushStorageException(error.toString())
}
