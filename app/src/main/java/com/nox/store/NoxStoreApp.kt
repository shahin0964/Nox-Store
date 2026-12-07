package com.nox.store

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.nox.store.data.repository.AdminRepository
import com.nox.store.data.repository.AppsRepository
import com.nox.store.data.repository.DeveloperRepository
import com.nox.store.data.repository.DownloadManager
import com.nox.store.data.repository.SettingsRepository
import com.nox.store.data.repository.ReviewsRepository
import com.nox.store.data.repository.UserPrefsRepository
import com.nox.store.worker.AutoUpdateWorker
import com.nox.store.worker.NotificationHelper

class NoxStoreApp : Application(), ImageLoaderFactory {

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
                wifiOnly = settings.wifiOnly,
                replaceExisting = false
            )
        }
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.15)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(50L * 1024L * 1024L)
                    .build()
            }
            .respectCacheHeaders(false)
            .build()
    }

    companion object {
        lateinit var instance: NoxStoreApp
            private set
    }
}
