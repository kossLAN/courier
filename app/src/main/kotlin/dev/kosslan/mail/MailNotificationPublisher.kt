package dev.kosslan.mail

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.kosslan.mail.core.data.avatar.SenderFaviconRepository
import dev.kosslan.mail.core.data.settings.SettingsRepository
import dev.kosslan.mail.core.model.EmailSummary
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

internal class MailNotificationPublisher
@Inject
constructor(
    @param:ApplicationContext private val context: Context,
    private val iconLoader: NotificationIconLoader,
    private val settingsRepository: SettingsRepository,
) {
    fun canPublish(): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled() &&
        (
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
            )

    suspend fun publish(accountId: String, email: EmailSummary) {
        if (!canPublish()) {
            return
        }
        if (!settingsRepository.observe(accountId).first().notifications.emailEnabled) {
            return
        }
        val senderName = email.sender?.name.orEmpty()
        val senderEmail = email.sender?.email.orEmpty()
        val largeIcon =
            iconLoader.load(senderEmail)
                ?: letterAvatar(senderName, senderEmail)
        val channelId = ensureChannel(accountId)
        val notification =
            NotificationCompat
                .Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_notification_mail)
                .setLargeIcon(largeIcon)
                .setContentTitle(
                    senderName.ifBlank {
                        senderEmail.ifBlank { context.getString(R.string.notification_new_mail) }
                    },
                ).setContentText(
                    email.subject ?: context.getString(R.string.notification_no_subject),
                ).setStyle(
                    email.preview
                        ?.takeIf(String::isNotBlank)
                        ?.let(NotificationCompat.BigTextStyle()::bigText),
                ).setContentIntent(contentIntent(accountId, email))
                .setAutoCancel(true)
                .setCategory(NotificationCompat.CATEGORY_EMAIL)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setGroup(notificationGroup(accountId))
                .build()
        try {
            NotificationManagerCompat
                .from(context)
                .notify(notificationTag(accountId, email.id), NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permission can be revoked between the explicit check and notify().
        }
    }

    private fun ensureChannel(accountId: String): String {
        val channelId = notificationChannel(accountId)
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannelGroup(
            NotificationChannelGroup(
                CHANNEL_GROUP_ID,
                context.getString(R.string.notification_channel_group),
            ),
        )
        manager.createNotificationChannel(
            NotificationChannel(
                channelId,
                context.getString(R.string.notification_channel_name, accountId),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.notification_channel_description)
                group = CHANNEL_GROUP_ID
            },
        )
        return channelId
    }

    private fun contentIntent(accountId: String, email: EmailSummary): PendingIntent {
        val intent =
            Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_NOTIFICATION_ACCOUNT_ID, accountId)
                .putExtra(EXTRA_NOTIFICATION_EMAIL_ID, email.id)
                .putExtra(EXTRA_NOTIFICATION_THREAD_ID, email.threadId)
                .putExtra(EXTRA_NOTIFICATION_SUBJECT, email.subject)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(
            context,
            notificationTag(accountId, email.id).hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

internal class NotificationIconLoader
@Inject
constructor(
    private val senderFaviconRepository: SenderFaviconRepository,
    @param:NotificationIoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun load(senderEmail: String?): Bitmap? =
        senderFaviconRepository.load(senderEmail)?.let { bytes ->
            withContext(ioDispatcher) {
                decodeSampledIcon(bytes)
            }
        }
}

private fun decodeSampledIcon(bytes: ByteArray): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sampleSize = 1
    while (
        bounds.outWidth / sampleSize > AVATAR_BITMAP_SIZE ||
        bounds.outHeight / sampleSize > AVATAR_BITMAP_SIZE
    ) {
        sampleSize *= 2
    }
    return BitmapFactory.decodeByteArray(
        bytes,
        0,
        bytes.size,
        BitmapFactory.Options().apply { inSampleSize = sampleSize },
    )
}

private fun letterAvatar(name: String, email: String): Bitmap {
    val bitmap = createBitmap(AVATAR_BITMAP_SIZE, AVATAR_BITMAP_SIZE)
    val canvas = Canvas(bitmap)
    val background = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = notificationAvatarColor(name, email)
    }
    canvas.drawCircle(
        AVATAR_BITMAP_SIZE / 2f,
        AVATAR_BITMAP_SIZE / 2f,
        AVATAR_BITMAP_SIZE / 2f,
        background,
    )
    val text =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = AVATAR_TEXT_SIZE
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    val baseline =
        AVATAR_BITMAP_SIZE / 2f -
            (text.fontMetrics.ascent + text.fontMetrics.descent) / 2f
    canvas.drawText(
        notificationInitials(name, email),
        AVATAR_BITMAP_SIZE / 2f,
        baseline,
        text,
    )
    return bitmap
}

private fun notificationChannel(accountId: String): String = "mail-account-${accountId.hashCode()}"

private fun notificationGroup(accountId: String): String = "mail-group-${accountId.hashCode()}"

private fun notificationTag(accountId: String, emailId: String): String =
    "mail:${accountId.hashCode()}:${emailId.hashCode()}"

private const val CHANNEL_GROUP_ID = "mail-accounts"
private const val NOTIFICATION_ID = 1
private const val AVATAR_BITMAP_SIZE = 192
private const val AVATAR_TEXT_SIZE = 72f
