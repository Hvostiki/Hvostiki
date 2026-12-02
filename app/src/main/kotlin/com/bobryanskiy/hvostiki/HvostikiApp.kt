package com.bobryanskiy.hvostiki

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.bobryanskiy.hvostiki.core.logging.impl.CrashlyticsTree
import com.bobryanskiy.hvostiki.data.sync.UserSessionCloudSync
import com.bobryanskiy.hvostiki.feature.pet.work.SyncScheduler
import dagger.hilt.android.HiltAndroidApp
import timber.log.Timber
import javax.inject.Inject

@HiltAndroidApp
class HvostikiApp : Application(), Configuration.Provider {

    @Inject
    lateinit var syncScheduler: SyncScheduler

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var userSessionCloudSync: UserSessionCloudSync

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .setMinimumLoggingLevel(
                if (BuildConfig.DEBUG) android.util.Log.DEBUG
                else android.util.Log.ERROR
            )
            .build()

    override fun onCreate() {
        super.onCreate()

        // 1. Логирование
        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        } else {
            Timber.plant(CrashlyticsTree())
        }

        // 3. Планируем периодическую синхронизацию
        syncScheduler.schedulePeriodicSync()
        syncScheduler.scheduleImmediateSync()

        userSessionCloudSync.start()
    }
}
