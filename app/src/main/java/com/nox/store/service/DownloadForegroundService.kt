package com.nox.store.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.nox.store.MainActivity
import com.nox.store.NoxStoreApp
import com.nox.store.R
import com.nox.store.data.model.DownloadState
import com.nox.store.worker.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Keeps APK downloads and PackageInstaller sessions alive when the user minimizes
 * or leaves Nox Store, preventing Android 12-16 background network throttling.
 * Automatically stops itself as soon as all downloads/installs finish.
 */
class DownloadForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var monitorJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundCompat(buildNotification("Preparing download…"))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundCompat(buildNotification("Downloading in background…"))
        ensureMonitoring()
        return START_NOT_STICKY
    }

    private fun ensureMonitoring() {
        if (monitorJob?.isActive == true) return
        monitorJob = serviceScope.launch {
            NoxStoreApp.instance.downloadManager.downloadStates.collectLatest { states ->
                val activeDownloads = states.values.filter {
                    it is DownloadState.Connecting || it is DownloadState.Downloading
                }
                val activeInstalls = states.values.filter {
                    it is DownloadState.Downloaded || it is DownloadState.Installing
                }

                if (activeDownloads.isNotEmpty() || activeInstalls.isNotEmpty()) {
                    val text = when {
                        activeDownloads.isNotEmpty() -> {
                            val first = activeDownloads.filterIsInstance<DownloadState.Downloading>().firstOrNull()
                            if (first != null && activeDownloads.size == 1) {
                                "Downloading… ${first.progressPercent}% (${first.formattedSpeed})"
                            } else {
                                "Downloading ${activeDownloads.size} app(s)…"
                            }
                        }
                        else -> "Installing ${activeInstalls.size} app(s)…"
                    }
                    startForegroundCompat(buildNotification(text))
                } else {
                    // Brief grace window in case another queued item is about to start
                    delay(1500L)
                    val stillIdle = NoxStoreApp.instance.downloadManager.downloadStates.value.values.none {
                        it is DownloadState.Connecting ||
                            it is DownloadState.Downloading ||
                            it is DownloadState.Downloaded ||
                            it is DownloadState.Installing
                    }
                    if (stillIdle) {
                        stopForegroundCompat()
                        stopSelf()
                    }
                }
            }
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    FOREGROUND_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(FOREGROUND_ID, notification)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not promote download service to foreground: ${e.message}")
        }
    }

    private fun stopForegroundCompat() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        } catch (_: Exception) {}
    }

    private fun buildNotification(statusText: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, NotificationHelper.CHANNEL_DOWNLOADS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Nox Store")
            .setContentText(statusText)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "DownloadFgService"
        private const val FOREGROUND_ID = 3002

        fun start(context: Context) {
            try {
                val intent = Intent(context, DownloadForegroundService::class.java)
                ContextCompat.startForegroundService(context, intent)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to start DownloadForegroundService: ${e.message}")
            }
        }
    }
}
