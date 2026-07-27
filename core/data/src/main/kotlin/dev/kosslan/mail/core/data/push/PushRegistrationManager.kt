package dev.kosslan.mail.core.data.push

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.common.Clock
import dev.kosslan.mail.core.data.mail.mailResult
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Suppress("TooManyFunctions") // Owns the indivisible Stalwart registration choreography.
internal class PushRegistrationManager(
    private val storage: PushRegistrationStorage,
    private val remoteForAccount: suspend (String) -> PushJmapDataSource,
    private val relay: PushRelay,
    private val clock: Clock,
    private val deviceClientIdFactory: () -> String,
) {
    private val accountMutexes = ConcurrentHashMap<String, Mutex>()
    private val inFlightRegistrations =
        ConcurrentHashMap<String, Deferred<AppResult<PushRegistration>>>()

    suspend fun register(
        accountId: String,
        accountLabel: String,
        fcmToken: String,
        relayBaseUrl: String,
    ): AppResult<PushRegistration> {
        val pending = CompletableDeferred<AppResult<PushRegistration>>()
        val existing = inFlightRegistrations.putIfAbsent(accountId, pending)
        if (existing != null) {
            return existing.await()
        }
        return completeRegistration(accountId, accountLabel, fcmToken, relayBaseUrl, pending)
    }

    suspend fun registrations(): AppResult<List<PushRegistration>> = pushResult(storage::all)

    suspend fun accountIdForDeviceClientId(deviceClientId: String): AppResult<String?> =
        when (val registrations = registrations()) {
            is AppResult.Success ->
                AppResult.Success(
                    registrations.value
                        .firstOrNull { it.deviceClientId == deviceClientId }
                        ?.accountId,
                )

            is AppResult.Failure -> registrations
        }

    suspend fun teardown(accountId: String): AppResult<Unit> = accountMutex(accountId).withLock {
        val registration =
            when (val stored = pushResult { storage.get(accountId) }) {
                is AppResult.Success -> stored.value
                is AppResult.Failure -> return@withLock stored
            } ?: return@withLock AppResult.Success(Unit)
        val remoteResult =
            pushResult {
                registration.subscriptionId?.let { subscriptionId ->
                    remoteForAccount(accountId).destroy(subscriptionId)
                }
                Unit
            }
        val relayResult =
            pushResult {
                relay.deregister(registration.relayBaseUrl, registration.deviceClientId)
            }
        val storageResult = pushResult { storage.delete(accountId) }
        firstFailure(remoteResult, relayResult, storageResult)
    }

    private suspend fun completeRegistration(
        accountId: String,
        accountLabel: String,
        fcmToken: String,
        relayBaseUrl: String,
        pending: CompletableDeferred<AppResult<PushRegistration>>,
    ): AppResult<PushRegistration> {
        val outcome =
            runCatching {
                accountMutex(accountId).withLock {
                    pushResult {
                        registerLocked(
                            accountId = accountId,
                            accountLabel = accountLabel,
                            fcmToken = fcmToken,
                            relayBaseUrl = relayBaseUrl.normalizedRelayUrl(),
                        )
                    }
                }
            }
        outcome.fold(pending::complete, pending::completeExceptionally)
        inFlightRegistrations.remove(accountId, pending)
        return outcome.getOrThrow()
    }

    private suspend fun registerLocked(
        accountId: String,
        accountLabel: String,
        fcmToken: String,
        relayBaseUrl: String,
    ): PushRegistration {
        require(accountId.isNotBlank()) { "Account id must not be blank" }
        require(accountLabel.isNotBlank()) { "Account label must not be blank" }
        require(fcmToken.isNotBlank()) { "FCM token must not be blank" }

        val remote = remoteForAccount(accountId)
        val stored =
            prepareRegistration(accountId, relayBaseUrl, remote).copy(fcmToken = fcmToken)
        storage.save(stored)
        relay.register(relayBaseUrl, stored.deviceClientId, fcmToken, accountLabel)

        val subscriptions = remote.list()
        val current = subscriptions.firstOrNull { it.id == stored.subscriptionId }
        return if (keepCurrentSubscription(current, remote)) {
            stored
        } else {
            reapStaleSubscriptions(
                subscriptions = subscriptions.filterNot { it.id == current?.id },
                currentDeviceClientId = stored.deviceClientId,
                relayBaseUrl = relayBaseUrl,
                remote = remote,
            )
            createAndVerify(stored, relayBaseUrl, remote)
        }
    }

    private suspend fun keepCurrentSubscription(
        current: RemotePushSubscription?,
        remote: PushJmapDataSource,
    ): Boolean = when {
        current == null -> false

        current.expires.isFreshEnough() -> true

        remote.update(current.id, renewalExpiry(), PUSH_TYPES) -> true

        else -> {
            remote.destroy(current.id)
            false
        }
    }

    private suspend fun createAndVerify(
        stored: PushRegistration,
        relayBaseUrl: String,
        remote: PushJmapDataSource,
    ): PushRegistration {
        val subscriptionId =
            remote.create(
                deviceClientId = stored.deviceClientId,
                url = relayBaseUrl.pushCallbackUrl(stored.deviceClientId),
                types = PUSH_TYPES,
                expires = renewalExpiry(),
            )
        val pending = stored.copy(subscriptionId = subscriptionId)
        storage.save(pending)
        val verificationCode =
            relay.awaitVerificationCode(relayBaseUrl, stored.deviceClientId)
        remote.verify(subscriptionId, verificationCode)
        return pending
    }

    private suspend fun prepareRegistration(
        accountId: String,
        relayBaseUrl: String,
        remote: PushJmapDataSource,
    ): PushRegistration {
        val existing = storage.get(accountId)
        return when {
            existing == null ->
                PushRegistration(
                    accountId = accountId,
                    deviceClientId = deviceClientIdFactory(),
                    subscriptionId = null,
                    relayBaseUrl = relayBaseUrl,
                )

            existing.relayBaseUrl == relayBaseUrl -> existing

            else -> {
                existing.subscriptionId?.let { remote.destroy(it) }
                relay.deregister(existing.relayBaseUrl, existing.deviceClientId)
                existing.copy(subscriptionId = null, relayBaseUrl = relayBaseUrl)
            }
        }
    }

    private suspend fun reapStaleSubscriptions(
        subscriptions: List<RemotePushSubscription>,
        currentDeviceClientId: String,
        relayBaseUrl: String,
        remote: PushJmapDataSource,
    ) {
        subscriptions.forEach { subscription ->
            val safeToDestroy =
                subscription.deviceClientId == currentDeviceClientId ||
                    relay.activity(relayBaseUrl, subscription.deviceClientId) ==
                    RelayActivity.INACTIVE
            if (safeToDestroy) {
                remote.destroy(subscription.id)
            }
        }
    }

    private fun Instant?.isFreshEnough(): Boolean =
        this != null && toEpochMilli() > clock.nowEpochMillis() + RENEWAL_THRESHOLD_MILLIS

    private fun renewalExpiry(): Instant =
        Instant.ofEpochMilli(clock.nowEpochMillis() + SUBSCRIPTION_LIFETIME_MILLIS)

    private fun accountMutex(accountId: String): Mutex = accountMutexes.getOrPut(accountId, ::Mutex)
}

private fun String.normalizedRelayUrl(): String {
    val normalized = trim().trimEnd('/')
    require(normalized.startsWith("https://") && normalized.length > "https://".length) {
        "Push relay URL must use HTTPS"
    }
    return normalized
}

private fun String.pushCallbackUrl(deviceClientId: String): String {
    val encoded =
        URLEncoder
            .encode(deviceClientId, StandardCharsets.UTF_8.name())
            .replace("+", "%20")
    return "$this/api/push/jmap/$encoded"
}

private val PUSH_TYPES = listOf("Email", "EmailDelivery", "Mailbox")
private const val RENEWAL_THRESHOLD_MILLIS = 7L * 24 * 60 * 60 * 1_000
private const val SUBSCRIPTION_LIFETIME_MILLIS = 90L * 24 * 60 * 60 * 1_000

private fun firstFailure(vararg results: AppResult<Unit>): AppResult<Unit> =
    results.firstOrNull { it is AppResult.Failure } ?: AppResult.Success(Unit)

private suspend fun <Value> pushResult(block: suspend () -> Value): AppResult<Value> = try {
    mailResult(block)
} catch (error: PushStorageException) {
    AppResult.Failure(AppError.Storage(error.message))
}
