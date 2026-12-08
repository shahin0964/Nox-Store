package com.nox.store.data.repository

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.nox.store.NoxStoreApp
import com.nox.store.data.model.AppItem
import com.nox.store.data.model.DownloadState
import com.nox.store.service.DownloadForegroundService
import com.nox.store.worker.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

class DownloadManager(private val context: Context) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val activeJobs = mutableMapOf<String, Job>()

    private val _downloadStates = MutableStateFlow<Map<String, DownloadState>>(emptyMap())
    val downloadStates: StateFlow<Map<String, DownloadState>> = _downloadStates.asStateFlow()

    private val apkDir: File by lazy {
        File(context.cacheDir, "apks").apply {
            if (!exists()) mkdirs()
        }
    }

    private fun getDestinationFile(app: AppItem): File {
        val cleanVersion = app.latestVersionName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return File(apkDir, "${app.packageName}_${cleanVersion}_v${app.latestVersionCode}.apk")
    }

    private fun sha256Of(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(65536)
            var read: Int
            while (input.read(buffer).also { read = it } != -1) {
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** True when no hash is published, or the file matches the published SHA-256. */
    private fun matchesExpectedHash(file: File, expectedSha256: String): Boolean {
        val expected = expectedSha256.trim().lowercase()
        if (expected.length != 64) return true
        return try {
            sha256Of(file) == expected
        } catch (e: Exception) {
            Log.w(TAG, "Hash check failed for ${file.name}", e)
            false
        }
    }

    private fun isValidCachedApk(file: File, expectedSize: Long, expectedSha256: String = ""): Boolean {
        if (!file.exists() || file.length() == 0L) return false
        if (expectedSize > 0L && file.length() != expectedSize) return false
        if (!matchesExpectedHash(file, expectedSha256)) return false
        return try {
            context.packageManager.getPackageArchiveInfo(file.absolutePath, 0) != null
        } catch (_: Exception) {
            false
        }
    }

    fun startDownload(app: AppItem, autoInstall: Boolean = true, unattended: Boolean = true) {
        if (activeJobs[app.packageName]?.isActive == true) {
            Log.d(TAG, "Download already in progress for ${app.packageName}")
            return
        }

        DownloadForegroundService.start(context)

        val job = scope.launch {
            try {
                executeDownloadAndInstall(app, autoInstall, unattended)
            } finally {
                activeJobs.remove(app.packageName)
            }
        }

        activeJobs[app.packageName] = job
    }

    suspend fun executeDownloadAndInstall(
        app: AppItem,
        autoInstall: Boolean = true,
        unattended: Boolean = true
    ) = withContext(Dispatchers.IO) {
        val destinationFile = getDestinationFile(app)

        // Reuse valid already-downloaded APK instead of re-downloading
        if (isValidCachedApk(destinationFile, app.sizeBytes, app.sha256)) {
            Log.i(TAG, "Reusing cached valid APK for ${app.packageName}: ${destinationFile.name}")
            updateState(app.packageName, DownloadState.Downloaded(destinationFile))
            if (autoInstall) {
                triggerInstall(app, destinationFile, unattended)
            }
            return@withContext
        }

        updateState(app.packageName, DownloadState.Connecting)
        NotificationHelper.showDownloadProgress(context, app.packageName, app.name, -1, 0L)
        val tempFile = File(apkDir, "${destinationFile.name}.tmp")

        try {
            // Resume support: if a partial file exists, ask the server for the remaining bytes only
            val alreadyDownloaded = if (tempFile.exists()) tempFile.length() else 0L
            val requestBuilder = Request.Builder()
                .url(app.downloadUrl)
                .header("User-Agent", "NoxStore/1.0.0")
            if (alreadyDownloaded > 0L) {
                requestBuilder.header("Range", "bytes=$alreadyDownloaded-")
            }
            val request = requestBuilder.build()

            client.newCall(request).execute().use { response ->
                if (response.code == 416) {
                    // Partial file is invalid for this URL (e.g. file changed) -> start over next time
                    tempFile.delete()
                    updateState(app.packageName, DownloadState.Failed("Download was reset, please try again"))
                    return@withContext
                }
                if (!response.isSuccessful) {
                    val error = "HTTP ${response.code}: ${response.message}"
                    updateState(app.packageName, DownloadState.Failed(error))
                    return@withContext
                }

                val body = response.body ?: run {
                    updateState(app.packageName, DownloadState.Failed("Empty response body"))
                    return@withContext
                }

                val isResumed = response.code == 206 && alreadyDownloaded > 0L
                val startOffset = if (isResumed) alreadyDownloaded else 0L
                val totalBytes = if (body.contentLength() > 0) body.contentLength() + startOffset else app.sizeBytes
                var downloadedBytes = startOffset
                if (isResumed) {
                    Log.i(TAG, "Resuming ${app.packageName} from $startOffset bytes")
                }
                var lastProgressUpdate = System.currentTimeMillis()
                var lastNotifUpdate = 0L
                var bytesSinceLastUpdate = 0L
                var currentSpeed = 0L

                val inputStream: InputStream = body.byteStream()
                FileOutputStream(tempFile, isResumed).use { outputStream ->
                    val buffer = ByteArray(32768)
                    var read: Int

                    while (inputStream.read(buffer).also { read = it } != -1) {
                        ensureActive() // stop promptly when the user cancels / pauses
                        outputStream.write(buffer, 0, read)
                        downloadedBytes += read
                        bytesSinceLastUpdate += read

                        val now = System.currentTimeMillis()
                        val timeDiff = now - lastProgressUpdate
                        if (timeDiff >= 300) {
                            currentSpeed = ((bytesSinceLastUpdate * 1000L) / timeDiff)
                            val progress = if (totalBytes > 0) downloadedBytes.toFloat() / totalBytes else 0f
                            val clamped = progress.coerceIn(0f, 1f)
                            updateState(
                                app.packageName,
                                DownloadState.Downloading(
                                    progress = clamped,
                                    speedBytesPerSec = currentSpeed,
                                    downloadedBytes = downloadedBytes,
                                    totalBytes = totalBytes
                                )
                            )
                            if (now - lastNotifUpdate >= 700) {
                                val pct = if (totalBytes > 0) (clamped * 100).toInt() else -1
                                NotificationHelper.showDownloadProgress(
                                    context,
                                    app.packageName,
                                    app.name,
                                    pct,
                                    currentSpeed
                                )
                                lastNotifUpdate = now
                            }
                            lastProgressUpdate = now
                            bytesSinceLastUpdate = 0L
                        }
                    }
                    outputStream.flush()
                }
                inputStream.close()
                NotificationHelper.cancelDownloadProgress(context, app.packageName)

                // Security: verify the APK against the published SHA-256 before installing
                if (!matchesExpectedHash(tempFile, app.sha256)) {
                    tempFile.delete()
                    Log.e(TAG, "SHA-256 mismatch for ${app.packageName}; refusing to install")
                    updateState(
                        app.packageName,
                        DownloadState.Failed("Security check failed: the downloaded file doesn't match the published version. Please try again later.")
                    )
                    return@withContext
                }

                if (destinationFile.exists()) destinationFile.delete()
                if (!tempFile.renameTo(destinationFile)) {
                    tempFile.copyTo(destinationFile, overwrite = true)
                    tempFile.delete()
                }

                updateState(app.packageName, DownloadState.Downloaded(destinationFile))

                if (autoInstall) {
                    triggerInstall(app, destinationFile, unattended)
                }
            }
        } catch (e: CancellationException) {
            // Paused / cancelled by the user: keep the partial file so the next attempt resumes
            NotificationHelper.cancelDownloadProgress(context, app.packageName)
            Log.i(TAG, "Download paused for ${app.packageName} (${tempFile.length()} bytes kept)")
            throw e
        } catch (e: Exception) {
            // Keep the partial file: tapping Retry continues from where it stopped
            NotificationHelper.cancelDownloadProgress(context, app.packageName)
            Log.e(TAG, "Download error for ${app.packageName}", e)
            updateState(
                app.packageName,
                DownloadState.Failed(e.localizedMessage ?: "Download failed — tap Retry to continue")
            )
        }
    }

    /** Installed versionCode of [packageName] on this device, or null. */
    private fun installedVersionCode(packageName: String): Long? {
        return try {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, 0)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun triggerInstall(app: AppItem, apkFile: File, unattended: Boolean) {
        // Read the real versionCode/minSdk from the APK and remember it for this release.
        val meta = ReleaseTracker.readApkMeta(context, apkFile)
        if (meta == null) {
            apkFile.delete()
            ReleaseTracker.recordFailure(context, app)
            updateState(app.packageName, DownloadState.Failed("Downloaded file is not a valid APK"))
            return
        }
        ReleaseTracker.remember(context, app, meta)

        // Compatibility: never try to install an app this Android version can't run.
        if (meta.minSdk > Build.VERSION.SDK_INT) {
            val need = AppItem.androidVersionLabel(meta.minSdk)
            DevLog.log(context, "Install", "${app.name} needs $need — skipped on this device")
            updateState(app.packageName, DownloadState.Failed("Needs $need or newer"))
            NoxStoreApp.instance.appsRepository.refreshInstalledStatus()
            return
        }

        // Loop guard: same or older build already installed -> nothing to do.
        val installedPkg = meta.packageName.ifBlank { app.packageName }
        val installedCode = installedVersionCode(installedPkg)
        if (installedCode != null && meta.versionCode <= installedCode) {
            DevLog.log(context, "Install", "${app.name}: APK code ${meta.versionCode} <= installed $installedCode — already up to date, skipped")
            ReleaseTracker.clearFailures(context, app)
            updateState(app.packageName, DownloadState.Installed)
            NotificationHelper.cancelDownloadProgress(context, app.packageName)
            NoxStoreApp.instance.appsRepository.refreshInstalledStatus()
            return
        }

        if (!InstallerManager.canInstallPackages(context)) {
            InstallerManager.openInstallPermissionSettings(context)
            updateState(app.packageName, DownloadState.Failed("Enable 'Install unknown apps' for Nox Store, then tap Install"))
            return
        }

        DevLog.log(context, "Install", "${app.name}: installing APK code ${meta.versionCode} (${meta.versionName})")
        updateState(app.packageName, DownloadState.Installing)
        val success = InstallerManager.installApk(
            context = context,
            apkFile = apkFile,
            packageName = app.packageName,
            unattended = unattended
        )
        if (!success) {
            ReleaseTracker.recordFailure(context, app)
            updateState(app.packageName, DownloadState.Failed("Installation failed to launch"))
        }
    }

    fun isBusy(packageName: String): Boolean = activeJobs[packageName]?.isActive == true

    /** Developer option: delete cached APKs. Returns bytes freed. */
    fun clearApkCache(): Long {
        var freed = 0L
        apkDir.listFiles()?.forEach { f ->
            freed += f.length()
            f.delete()
        }
        return freed
    }

    fun apkCacheSize(): Long = apkDir.listFiles()?.sumOf { it.length() } ?: 0L

    fun cancelDownload(packageName: String) {
        activeJobs[packageName]?.cancel()
        activeJobs.remove(packageName)
        NotificationHelper.cancelDownloadProgress(context, packageName)
        updateState(packageName, DownloadState.Idle)
    }

    fun setInstalled(packageName: String) {
        updateState(packageName, DownloadState.Installed)
    }

    fun setFailed(packageName: String, error: String) {
        updateState(packageName, DownloadState.Failed(error))
    }

    fun clearState(packageName: String) {
        updateState(packageName, DownloadState.Idle)
    }

    private fun updateState(packageName: String, state: DownloadState) {
        _downloadStates.update { current ->
            current.toMutableMap().apply {
                put(packageName, state)
            }
        }
    }

    companion object {
        private const val TAG = "DownloadManager"
    }
}
