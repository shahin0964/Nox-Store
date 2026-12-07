package com.nox.store.worker

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.nox.store.NoxStoreApp
import com.nox.store.data.repository.DevLog
import com.nox.store.data.repository.InstallerManager
import com.nox.store.data.repository.ReleaseTracker
import java.util.concurrent.TimeUnit

/**
 * Background auto-update.
 *
 * Android 12+ : updates install silently when Nox Store is the app's installer
 *               (installed from Nox Store) and the app's targetSdk is recent enough.
 * Android 8–11: Android does not allow silent installs, so the APK is downloaded in
 *               the background and a "Tap to install" notification is shown.
 *
 * Safety:
 *  - incompatible apps (minSdk > this device) are skipped
 *  - a release that failed [ReleaseTracker] max times is not retried automatically
 *  - Nox Store updates itself LAST, because installing it restarts the process
 */
class AutoUpdateWorker(
    private val context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        val settingsRepo = NoxStoreApp.instance.settingsRepository
        val appsRepo = NoxStoreApp.instance.appsRepository
        val downloadManager = NoxStoreApp.instance.downloadManager
        val manual = inputData.getBoolean(KEY_MANUAL, false)

        val settings = settingsRepo.settings.value
        if (!settings.autoUpdateEnabled && !manual) {
            DevLog.markAutoCheck(context, "Skipped: auto-update off")
            return Result.success()
        }

        DevLog.log(context, "AutoUpdate", if (manual) "Manual check started" else "Periodic check started")

        try {
            appsRepo.refreshInstalledStatus()
            appsRepo.fetchRemoteCentralRegistrySync()
        } catch (e: Exception) {
            DevLog.log(context, "AutoUpdate", "Catalog refresh failed: ${e.message}")
            DevLog.markAutoCheck(context, "Network error, will retry")
            return if (runAttemptCount < 3) Result.retry() else Result.success()
        }

        val all = appsRepo.apps.value.filter { it.hasUpdate }
        val selfPkg = context.packageName
        val updates = all
            .filter { it.isCompatible }
            .filter { settings.autoUpdateBeta || !it.isBeta }
            .filter { ReleaseTracker.shouldAutoUpdate(context, it) }
            .sortedBy { if (it.packageName == selfPkg) 1 else 0 } // self-update last

        val skipped = all.size - updates.size
        if (skipped > 0) {
            DevLog.log(context, "AutoUpdate", "$skipped update(s) skipped (incompatible, beta off, or failed 3x)")
        }

        if (updates.isEmpty()) {
            DevLog.markAutoCheck(context, "All apps up to date")
            return Result.success()
        }

        DevLog.log(context, "AutoUpdate", "Found ${updates.size}: ${updates.joinToString { it.name }}")

        if (settings.notifyOnUpdate) {
            NotificationHelper.showUpdatesAvailable(context, updates.size, updates.joinToString(", ") { it.name })
        }

        if (settings.unattendedMode || manual) {
            // Keep the worker alive for big downloads (WorkManager's normal limit is ~10 min).
            tryPromoteToForeground(updates.size)

            if (!InstallerManager.canInstallPackages(context)) {
                DevLog.log(context, "AutoUpdate", "'Install unknown apps' not allowed for Nox Store — cannot install")
            }

            for (app in updates) {
                if (downloadManager.isBusy(app.packageName)) continue
                DevLog.log(context, "AutoUpdate", "Updating ${app.name} → ${app.latestVersionName}")
                try {
                    downloadManager.executeDownloadAndInstall(
                        app = app,
                        autoInstall = true,
                        unattended = true
                    )
                } catch (e: Exception) {
                    ReleaseTracker.recordFailure(context, app)
                    DevLog.log(context, "AutoUpdate", "${app.name} failed: ${e.message}")
                }
            }
        }

        DevLog.markAutoCheck(context, "${updates.size} update(s) processed")
        return Result.success()
    }

    private suspend fun tryPromoteToForeground(count: Int) {
        try {
            setForeground(createForegroundInfo(count))
        } catch (e: Exception) {
            // Android 12+ may refuse to start a foreground service from the background.
            Log.w(TAG, "Could not run as foreground: ${e.message}")
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = createForegroundInfo(1)

    private fun createForegroundInfo(count: Int): ForegroundInfo {
        val notification = NotificationCompat.Builder(context, NotificationHelper.CHANNEL_DOWNLOADS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Nox Store")
            .setContentText("Updating $count app(s)…")
            .setOngoing(true)
            .setSilent(true)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(FOREGROUND_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(FOREGROUND_ID, notification)
        }
    }

    companion object {
        private const val TAG = "AutoUpdateWorker"
        const val WORK_NAME = "nox_store_periodic_update"
        const val WORK_NAME_NOW = "nox_store_update_now"
        private const val KEY_MANUAL = "manual"
        private const val FOREGROUND_ID = 3001

        fun schedule(
            context: Context,
            intervalHours: Long,
            wifiOnly: Boolean,
            replaceExisting: Boolean = false
        ) {
            val networkType = if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED

            val constraints = Constraints.Builder()
                .setRequiredNetworkType(networkType)
                .setRequiresBatteryNotLow(true)
                .build()

            val request = PeriodicWorkRequestBuilder<AutoUpdateWorker>(
                intervalHours.coerceAtLeast(1L),
                TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                .build()

            val policy = if (replaceExisting) {
                ExistingPeriodicWorkPolicy.UPDATE
            } else {
                ExistingPeriodicWorkPolicy.KEEP
            }
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                policy,
                request
            )
            Log.i(TAG, "Scheduled auto-update worker every $intervalHours hours (wifiOnly=$wifiOnly, replace=$replaceExisting)")
        }

        /** Developer option: run an update check right now. */
        fun runNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<AutoUpdateWorker>()
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
                )
                .setInputData(androidx.work.workDataOf(KEY_MANUAL to true))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                WORK_NAME_NOW,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
            Log.i(TAG, "Cancelled auto-update worker")
        }
    }
}
