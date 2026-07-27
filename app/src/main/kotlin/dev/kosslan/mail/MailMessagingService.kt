package dev.kosslan.mail

import android.annotation.SuppressLint
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
@SuppressLint("MissingFirebaseInstanceTokenRefresh") // Firebase 25 FID changes use onRegistered().
internal class MailMessagingService : FirebaseMessagingService() {
    @Inject lateinit var pushWorkScheduler: PushWorkScheduler

    override fun onMessageReceived(message: RemoteMessage) {
        pushWorkScheduler.scheduleNotification(message.data.values)
    }

    override fun onRegistered(installationId: String) {
        pushWorkScheduler.scheduleRegistration(installationId)
    }
}
