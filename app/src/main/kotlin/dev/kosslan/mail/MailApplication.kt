package dev.kosslan.mail

import android.app.Application
import android.content.pm.ApplicationInfo
import android.os.StrictMode
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import dagger.hilt.android.HiltAndroidApp
import dev.kosslan.mail.core.data.session.AccountBootstrapper
import dev.kosslan.mail.core.data.work.SyncWorkScheduler
import javax.inject.Inject

@HiltAndroidApp
class MailApplication :
    Application(),
    Configuration.Provider {
    @Inject lateinit var accountBootstrapper: AccountBootstrapper

    @Inject lateinit var syncWorkScheduler: SyncWorkScheduler

    @Inject internal lateinit var pushWorkScheduler: PushWorkScheduler

    @Inject lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            enableStrictMode()
        }
        accountBootstrapper.start()
        syncWorkScheduler.schedulePeriodicSync()
        syncWorkScheduler.scheduleCacheEviction()
        pushWorkScheduler.scheduleRenewal()
        if (FirebaseApp.getApps(this).isNotEmpty()) {
            FirebaseMessaging.getInstance().register()
        }
    }
}

private fun enableStrictMode() {
    StrictMode.setThreadPolicy(
        StrictMode.ThreadPolicy
            .Builder()
            .detectAll()
            .penaltyLog()
            .build(),
    )
    StrictMode.setVmPolicy(
        StrictMode.VmPolicy
            .Builder()
            .detectAll()
            .penaltyLog()
            .build(),
    )
}
