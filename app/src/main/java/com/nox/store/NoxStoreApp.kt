package com.nox.store

import android.app.Application
import com.nox.store.data.repository.AdminRepository
import com.nox.store.data.repository.AppsRepository
import com.nox.store.data.repository.DeveloperRepository
import com.nox.store.data.repository.DownloadManager
import com.nox.store.data.repository.SettingsRepository
import com.nox.store.data.repository.ReviewsRepository
import com.nox.store.data.repository.UserPrefsRepository
import com.nox.store.worker.AutoUpdateWorker
import com.nox.store.worker.NotificationHelper

class NoxStoreApp : Application() {

    lateinit var settingsRepository: SettingsRepository
        private set

    lateinit var appsRepository: AppsRepository
        private set

    lateinit var downloadManager: DownloadManager
        private set

    lateinit var developerRepository: DeveloperRepository
        private set

    lateinit var adminRepository: AdminRepository
        private set

    lateinit var userPrefsRepository: UserPrefsRepository
        private set

    lateinit var reviewsRepository: ReviewsRepository
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this

        settingsRepository = SettingsRepository(this)
        userPrefsRepository = UserPrefsRepository(this)
        reviewsRepository = ReviewsRepository(this)
        adminRepository = AdminRepository(this)
        developerRepository = DeveloperRepository(this)
        appsRepository = AppsRepository(this)
        downloadManager = DownloadManager(this)

        NotificationHelper.createChannels(this)

        val settings = settingsRepository.settings.value
        if (settings.autoUpdateEnabled) {
            AutoUpdateWorker.schedule(
                context = this,
                intervalHours = settings.autoUpdateIntervalHours,
                wifiOnly = settings.wifiOnly
            )
        }
    }

    companion object {
        lateinit var instance: NoxStoreApp
            private set
    }
}
