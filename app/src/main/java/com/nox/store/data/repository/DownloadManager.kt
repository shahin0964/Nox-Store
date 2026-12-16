package com.nox.store.data.repository

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.DisplayMetrics
import android.util.Log
import java.util.Locale
import java.util.zip.ZipInputStream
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
import org.json.JSONObject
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
        if (app.splitsManifestUrl.isNotBlank()) {
            val deltaHandled = try {
                executeChangedSplitsUpdate(app, autoInstall, unattended)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Changed-split update failed for ${app.packageName}, falling back: ${e.message}")
                false
            }
            if (deltaHandled) return@withContext
        }

        if (app.splitsUrl.isNotBlank()) {
            val handled = try {
                executeSplitApksDownloadAndInstall(app, autoInstall, unattended)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Split APK install failed for ${app.packageName}, falling back to universal APK: ${e.message}")
                false
            }
            if (handled) return@withContext
        }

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

    private fun selectDeviceSplitNames(allNames: List<String>): Set<String> {
        val deviceAbis = Build.SUPPORTED_ABIS.map { it.replace('-', '_').lowercase() }
        val densityBucket = when {
            context.resources.displayMetrics.densityDpi <= DisplayMetrics.DENSITY_LOW -> "ldpi"
            context.resources.displayMetrics.densityDpi <= DisplayMetrics.DENSITY_MEDIUM -> "mdpi"
            context.resources.displayMetrics.densityDpi <= DisplayMetrics.DENSITY_TV -> "tvdpi"
            context.resources.displayMetrics.densityDpi <= DisplayMetrics.DENSITY_HIGH -> "hdpi"
            context.resources.displayMetrics.densityDpi <= DisplayMetrics.DENSITY_XHIGH -> "xhdpi"
            context.resources.displayMetrics.densityDpi <= DisplayMetrics.DENSITY_XXHIGH -> "xxhdpi"
            else -> "xxxhdpi"
        }
        val lang = Locale.getDefault().language.lowercase()

        val selectedAbi = deviceAbis.firstOrNull { abi ->
            allNames.any { it.lowercase().endsWith("-$abi.apk") }
        }
        val hasDensity = allNames.any { it.lowercase().endsWith("-$densityBucket.apk") }
        val fallbackDensity = if (!hasDensity) {
            listOf("xxhdpi", "xxxhdpi", "xhdpi", "hdpi", "mdpi", "anydpi")
                .firstOrNull { d -> allNames.any { it.lowercase().endsWith("-$d.apk") } }
        } else densityBucket

        return allNames.filter { raw ->
            val name = raw.substringAfterLast('/').lowercase()
            name.endsWith(".apk") && (
                name.contains("-master") ||
                    name == "universal.apk" ||
                    (selectedAbi != null && name.endsWith("-$selectedAbi.apk")) ||
                    (fallbackDensity != null && name.endsWith("-$fallbackDensity.apk")) ||
                    name.endsWith("-$lang.apk") ||
                    name.endsWith("-en.apk")
                )
        }.toSet()
    }

    /**
     * Play Store-style partial update: compares each required split APK's SHA-256 against the
     * splits already installed on this device (`sourceDir` + `splitSourceDirs`). Unchanged splits
     * are reused locally; ONLY changed splits are downloaded.
     */
    private suspend fun executeChangedSplitsUpdate(
        app: AppItem,
        autoInstall: Boolean,
        unattended: Boolean
    ): Boolean {
        val manifestReq = Request.Builder()
            .url(app.splitsManifestUrl)
            .header("User-Agent", "NoxStore/1.0.0")
            .build()

        val manifestJson = client.newCall(manifestReq).execute().use { res ->
            if (!res.isSuccessful) return false
            res.body?.string()?.let { JSONObject(it) } ?: return false
        }

        val splitsArr = manifestJson.optJSONArray("splits") ?: return false
        data class RemoteSplit(val name: String, val sha256: String, val size: Long, val url: String)

        val allRemote = mutableListOf<RemoteSplit>()
        for (i in 0 until splitsArr.length()) {
            val o = splitsArr.optJSONObject(i) ?: continue
            val name = o.optString("name")
            val sha = o.optString("sha256").lowercase()
            val url = o.optString("url")
            val size = o.optLong("size", 0L)
            if (name.isNotBlank() && sha.length == 64 && url.isNotBlank()) {
                allRemote.add(RemoteSplit(name, sha, size, url))
            }
        }
        if (allRemote.isEmpty()) return false

        val wantedNames = selectDeviceSplitNames(allRemote.map { it.name })
        val neededSplits = allRemote.filter { it.name in wantedNames }
        if (neededSplits.isEmpty()) return false

        // Map SHA-256 -> local File for already-installed base & split APKs on this device
        val installedBySha = mutableMapOf<String, File>()
        try {
            val appInfo = context.packageManager.getApplicationInfo(app.packageName, 0)
            val localPaths = buildList {
                appInfo.sourceDir?.let { add(it) }
                appInfo.splitSourceDirs?.let { addAll(it) }
            }
            for (p in localPaths) {
                val f = File(p)
                if (f.exists() && f.canRead()) {
                    installedBySha[sha256Of(f)] = f
                }
            }
        } catch (_: Exception) {}

        val splitsDir = File(apkDir, "splits_${app.packageName}").apply {
            if (exists()) deleteRecursively()
            mkdirs()
        }

        val toDownload = neededSplits.filter { it.sha256 !in installedBySha }
        val totalDownloadBytes = toDownload.sumOf { it.size }.coerceAtLeast(1L)
        var downloadedBytes = 0L
        var lastProgressUpdate = System.currentTimeMillis()
        var lastNotifUpdate = 0L
        var bytesSinceLastUpdate = 0L

        if (toDownload.isNotEmpty()) {
            updateState(app.packageName, DownloadState.Connecting)
            NotificationHelper.showDownloadProgress(context, app.packageName, app.name, 0, 0L)
        }

        val finalFiles = mutableListOf<File>()
        for (split in neededSplits) {
            val reused = installedBySha[split.sha256]
            if (reused != null) {
                val copyTarget = File(splitsDir, split.name)
                reused.copyTo(copyTarget, overwrite = true)
                finalFiles.add(copyTarget)
                Log.i(TAG, "Reused unchanged split ${split.name} (${split.size} bytes saved)")
                continue
            }

            val outFile = File(splitsDir, split.name)
            val req = Request.Builder()
                .url(split.url)
                .header("User-Agent", "NoxStore/1.0.0")
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return false
                val body = res.body ?: return false
                body.byteStream().use { input ->
                    FileOutputStream(outFile).use { output ->
                        val buffer = ByteArray(32768)
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            output.write(buffer, 0, read)
                            downloadedBytes += read
                            bytesSinceLastUpdate += read
                            val now = System.currentTimeMillis()
                            val diff = now - lastProgressUpdate
                            if (diff >= 300) {
                                val speed = (bytesSinceLastUpdate * 1000L) / diff
                                val progress = (downloadedBytes.toFloat() / totalDownloadBytes).coerceIn(0f, 1f)
                                updateState(
                                    app.packageName,
                                    DownloadState.Downloading(progress, speed, downloadedBytes, totalDownloadBytes)
                                )
                                if (now - lastNotifUpdate >= 700) {
                                    NotificationHelper.showDownloadProgress(
                                        context,
                                        app.packageName,
                                        app.name,
                                        (progress * 100).toInt(),
                                        speed
                                    )
                                    lastNotifUpdate = now
                                }
                                lastProgressUpdate = now
                                bytesSinceLastUpdate = 0L
                            }
                        }
                        output.flush()
                    }
                }
            }
            if (!matchesExpectedHash(outFile, split.sha256)) {
                outFile.delete()
                return false
            }
            finalFiles.add(outFile)
        }
        NotificationHelper.cancelDownloadProgress(context, app.packageName)

        val masterApk = finalFiles.firstOrNull { it.name.contains("master") } ?: finalFiles.firstOrNull() ?: return false
        updateState(app.packageName, DownloadState.Downloaded(masterApk))
        if (!autoInstall) return true

        val meta = ReleaseTracker.readApkMeta(context, masterApk) ?: return false
        ReleaseTracker.remember(context, app, meta)
        if (meta.minSdk > Build.VERSION.SDK_INT) {
            val need = AppItem.androidVersionLabel(meta.minSdk)
            updateState(app.packageName, DownloadState.Failed("Needs $need or newer"))
            NoxStoreApp.instance.appsRepository.refreshInstalledStatus()
            return true
        }
        val installedCode = installedVersionCode(meta.packageName.ifBlank { app.packageName })
        if (installedCode != null && meta.versionCode <= installedCode) {
            ReleaseTracker.clearFailures(context, app)
            updateState(app.packageName, DownloadState.Installed)
            NoxStoreApp.instance.appsRepository.refreshInstalledStatus()
            return true
        }
        if (!InstallerManager.canInstallPackages(context)) {
            InstallerManager.openInstallPermissionSettings(context)
            updateState(app.packageName, DownloadState.Failed("Enable 'Install unknown apps' for Nox Store, then tap Install"))
            return true
        }

        updateState(app.packageName, DownloadState.Installing)
        val ok = InstallerManager.installSplitApks(context, finalFiles, app.packageName, unattended)
        if (!ok) {
            ReleaseTracker.recordFailure(context, app)
            updateState(app.packageName, DownloadState.Failed("Partial split installation failed"))
        }
        return true
    }

    private suspend fun executeSplitApksDownloadAndInstall(
        app: AppItem,
        autoInstall: Boolean,
        unattended: Boolean
    ): Boolean {
        val cleanVersion = app.latestVersionName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val apksFile = File(apkDir, "${app.packageName}_${cleanVersion}_v${app.latestVersionCode}.apks")
        val tempFile = File(apkDir, "${apksFile.name}.tmp")

        if (!apksFile.exists() || apksFile.length() == 0L || !matchesExpectedHash(apksFile, app.splitsSha256)) {
            updateState(app.packageName, DownloadState.Connecting)
            NotificationHelper.showDownloadProgress(context, app.packageName, app.name, -1, 0L)

            val request = Request.Builder()
                .url(app.splitsUrl)
                .header("User-Agent", "NoxStore/1.0.0")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return false
                val body = response.body ?: return false
                val totalBytes = if (body.contentLength() > 0) body.contentLength() else app.sizeBytes
                var downloadedBytes = 0L
                var lastProgressUpdate = System.currentTimeMillis()
                var lastNotifUpdate = 0L
                var bytesSinceLastUpdate = 0L

                body.byteStream().use { input ->
                    FileOutputStream(tempFile, false).use { output ->
                        val buffer = ByteArray(32768)
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            output.write(buffer, 0, read)
                            downloadedBytes += read
                            bytesSinceLastUpdate += read
                            val now = System.currentTimeMillis()
                            val diff = now - lastProgressUpdate
                            if (diff >= 300) {
                                val speed = (bytesSinceLastUpdate * 1000L) / diff
                                val progress = if (totalBytes > 0) (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
                                updateState(
                                    app.packageName,
                                    DownloadState.Downloading(progress, speed, downloadedBytes, totalBytes)
                                )
                                if (now - lastNotifUpdate >= 700) {
                                    val pct = if (totalBytes > 0) (progress * 100).toInt() else -1
                                    NotificationHelper.showDownloadProgress(context, app.packageName, app.name, pct, speed)
                                    lastNotifUpdate = now
                                }
                                lastProgressUpdate = now
                                bytesSinceLastUpdate = 0L
                            }
                        }
                        output.flush()
                    }
                }
                NotificationHelper.cancelDownloadProgress(context, app.packageName)

                if (!matchesExpectedHash(tempFile, app.splitsSha256)) {
                    tempFile.delete()
                    return false
                }
                if (apksFile.exists()) apksFile.delete()
                if (!tempFile.renameTo(apksFile)) {
                    tempFile.copyTo(apksFile, overwrite = true)
                    tempFile.delete()
                }
            }
        }

        val splitsDir = File(apkDir, "splits_${app.packageName}").apply {
            if (exists()) deleteRecursively()
            mkdirs()
        }

        val deviceAbis = Build.SUPPORTED_ABIS.map { it.replace('-', '_').lowercase() }
        val densityBucket = when {
            context.resources.displayMetrics.densityDpi <= DisplayMetrics.DENSITY_LOW -> "ldpi"
            context.resources.displayMetrics.densityDpi <= DisplayMetrics.DENSITY_MEDIUM -> "mdpi"
            context.resources.displayMetrics.densityDpi <= DisplayMetrics.DENSITY_TV -> "tvdpi"
            context.resources.displayMetrics.densityDpi <= DisplayMetrics.DENSITY_HIGH -> "hdpi"
            context.resources.displayMetrics.densityDpi <= DisplayMetrics.DENSITY_XHIGH -> "xhdpi"
            context.resources.displayMetrics.densityDpi <= DisplayMetrics.DENSITY_XXHIGH -> "xxhdpi"
            else -> "xxxhdpi"
        }
        val lang = Locale.getDefault().language.lowercase()

        val allEntries = mutableListOf<String>()
        ZipInputStream(apksFile.inputStream().buffered()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && entry.name.endsWith(".apk", ignoreCase = true)) {
                    allEntries.add(entry.name)
                }
                entry = zis.nextEntry
            }
        }

        val selectedAbi = deviceAbis.firstOrNull { abi ->
            allEntries.any { it.lowercase().endsWith("-$abi.apk") }
        }
        val hasDensity = allEntries.any { it.lowercase().endsWith("-$densityBucket.apk") }
        val fallbackDensity = if (!hasDensity) {
            listOf("xxhdpi", "xxxhdpi", "xhdpi", "hdpi", "mdpi", "anydpi")
                .firstOrNull { d -> allEntries.any { it.lowercase().endsWith("-$d.apk") } }
        } else densityBucket

        val extracted = mutableListOf<File>()
        ZipInputStream(apksFile.inputStream().buffered()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val name = entry.name.substringAfterLast('/').lowercase()
                if (!entry.isDirectory && name.endsWith(".apk")) {
                    val keep = name.contains("-master") ||
                        name == "universal.apk" ||
                        (selectedAbi != null && name.endsWith("-$selectedAbi.apk")) ||
                        (fallbackDensity != null && name.endsWith("-$fallbackDensity.apk")) ||
                        name.endsWith("-$lang.apk") ||
                        name.endsWith("-en.apk")

                    if (keep) {
                        val outFile = File(splitsDir, name)
                        FileOutputStream(outFile).use { fos ->
                            zis.copyTo(fos)
                        }
                        extracted.add(outFile)
                    }
                }
                entry = zis.nextEntry
            }
        }

        val masterApk = extracted.firstOrNull { it.name.contains("master") } ?: extracted.firstOrNull()
        if (masterApk == null) return false

        updateState(app.packageName, DownloadState.Downloaded(masterApk))
        if (!autoInstall) return true

        val meta = ReleaseTracker.readApkMeta(context, masterApk) ?: return false
        ReleaseTracker.remember(context, app, meta)

        if (meta.minSdk > Build.VERSION.SDK_INT) {
            val need = AppItem.androidVersionLabel(meta.minSdk)
            updateState(app.packageName, DownloadState.Failed("Needs $need or newer"))
            NoxStoreApp.instance.appsRepository.refreshInstalledStatus()
            return true
        }

        val installedCode = installedVersionCode(meta.packageName.ifBlank { app.packageName })
        if (installedCode != null && meta.versionCode <= installedCode) {
            ReleaseTracker.clearFailures(context, app)
            updateState(app.packageName, DownloadState.Installed)
            NotificationHelper.cancelDownloadProgress(context, app.packageName)
            NoxStoreApp.instance.appsRepository.refreshInstalledStatus()
            return true
        }

        if (!InstallerManager.canInstallPackages(context)) {
            InstallerManager.openInstallPermissionSettings(context)
            updateState(app.packageName, DownloadState.Failed("Enable 'Install unknown apps' for Nox Store, then tap Install"))
            return true
        }

        updateState(app.packageName, DownloadState.Installing)
        val ok = InstallerManager.installSplitApks(context, extracted, app.packageName, unattended)
        if (!ok) {
            ReleaseTracker.recordFailure(context, app)
            updateState(app.packageName, DownloadState.Failed("Split APK installation failed to launch"))
        }
        return true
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
