package dev.kosslan.mail

import android.content.Intent
import dev.kosslan.mail.core.data.auth.isRecognizedHandoffCallback

internal data class NotificationTarget(
    val accountId: String,
    val emailId: String,
    val threadId: String,
    val subject: String?,
)

internal object DeepLinkValidator {
    fun validateAuthCallback(callbackUrl: String?): String? =
        callbackUrl?.takeIf(::isRecognizedHandoffCallback)

    fun validate(intent: Intent, knownAccountIds: Set<String>): NotificationTarget? {
        val target =
            NotificationTarget(
                accountId = intent.getStringExtra(EXTRA_NOTIFICATION_ACCOUNT_ID).orEmpty(),
                emailId = intent.getStringExtra(EXTRA_NOTIFICATION_EMAIL_ID).orEmpty(),
                threadId = intent.getStringExtra(EXTRA_NOTIFICATION_THREAD_ID).orEmpty(),
                subject =
                    intent
                        .getStringExtra(EXTRA_NOTIFICATION_SUBJECT)
                        ?.take(MAX_NOTIFICATION_SUBJECT_LENGTH),
            )
        return validate(target, knownAccountIds)
    }

    fun validate(target: NotificationTarget, knownAccountIds: Set<String>): NotificationTarget? =
        target.takeIf {
            it.accountId in knownAccountIds &&
                it.emailId.isValidOpaqueId() &&
                it.threadId.isValidOpaqueId()
        }
}

private fun String.isValidOpaqueId(): Boolean = length in 1..MAX_JMAP_ID_LENGTH &&
    all { character -> character.code in MIN_VISIBLE_ASCII..MAX_VISIBLE_ASCII }

internal const val EXTRA_NOTIFICATION_ACCOUNT_ID = "notification-account-id"
internal const val EXTRA_NOTIFICATION_EMAIL_ID = "notification-email-id"
internal const val EXTRA_NOTIFICATION_THREAD_ID = "notification-thread-id"
internal const val EXTRA_NOTIFICATION_SUBJECT = "notification-subject"
private const val MAX_JMAP_ID_LENGTH = 255
private const val MAX_NOTIFICATION_SUBJECT_LENGTH = 500
private const val MIN_VISIBLE_ASCII = 0x21
private const val MAX_VISIBLE_ASCII = 0x7e
