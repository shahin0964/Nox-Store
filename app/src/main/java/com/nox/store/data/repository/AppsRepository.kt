package com.nox.store.data.repository

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Base64
import android.util.Log
import com.nox.store.NoxStoreApp
import com.nox.store.data.model.AppItem
import com.nox.store.data.model.StoreNotice
import com.nox.store.worker.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

class AppsRepository(private val context: Context) {
    private val client = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(4, 30, TimeUnit.SECONDS))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val scope = CoroutineScope(Dispatchers.IO)
    private val registryMutex = Mutex()
    private val gitHubSyncMutex = Mutex()
    @Volatile
    private var lastGitHubSyncMs: Long = 0L

    private val _apps = MutableStateFlow<List<AppItem>>(emptyList())
    val apps: StateFlow<List<AppItem>> = _apps.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val localPublishedFile by lazy {
        File(context.filesDir, "published_apps.json")
    }

    /** Last successfully downloaded apps.json, so the store works offline. */
    private val catalogCacheFile by lazy {
        File(context.filesDir, "catalog_cache.json")
    }

    init {
        loadCatalog()
        refreshInstalledStatus()
        fetchRemoteCentralRegistry()
    }

    private fun loadCatalog() {
        val list = mutableListOf<AppItem>()
        // 1. Always include official Nox Store as base self-updating app
        list.add(detectInstalledVersion(baseNoxStoreApp))

        // 2. Offline cache of the last downloaded catalog (shown instantly, even without internet)
        val cached = try {
            if (catalogCacheFile.exists()) parseAppsJson(catalogCacheFile.readText()) else emptyList()
        } catch (_: Exception) {
            emptyList()
        }
        list.addAll(cached.filter { it.packageName != baseNoxStoreApp.packageName }.map { detectInstalledVersion(it) })

        // 3. Load locally published apps by developers on this device
        list.addAll(loadLocalPublishedApps().map { detectInstalledVersion(it) })

        _apps.value = list.distinctBy { it.packageName }
    }

    fun refreshInstalledStatus() {
        val currentList = _apps.value.ifEmpty { listOf(baseNoxStoreApp) }
        _apps.value = currentList.map { detectInstalledVersion(it) }
    }

    /**
     * Option A (উপায় ক): GitHub-Powered Central Registry
     * Fetches published community apps from the central Nox-Store repository apps.json
     */
    fun fetchRemoteCentralRegistry(registryUrl: String = DEFAULT_REGISTRY_URL) {
        scope.launch {
            fetchRemoteCentralRegistrySync(registryUrl)
        }
    }

    suspend fun fetchRemoteCentralRegistrySync(registryUrl: String = DEFAULT_REGISTRY_URL) = withContext(Dispatchers.IO) {
        if (registryMutex.isLocked) return@withContext
        registryMutex.withLock {
            _isRefreshing.value = true
            try {
                val backendUrl = if (registryUrl == DEFAULT_REGISTRY_URL && StoreBackendConfig.isConfigured(context)) {
                    "${StoreBackendConfig.getBaseUrl(context)}/api/apps"
                } else {
                    null
                }

                val urlsToTry = listOfNotNull(backendUrl, registryUrl)
                for (targetUrl in urlsToTry) {
                    val fetched = fetchRegistryFromUrl(targetUrl, isBackendApi = targetUrl == backendUrl)
                    if (fetched) break
                }
            } catch (e: Exception) {
                Log.w(TAG, "Central registry fetch note: ${e.message}")
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    private suspend fun fetchRegistryFromUrl(url: String, isBackendApi: Boolean = false): Boolean {
        return try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "NoxStore/1.0.0")
                .header("Cache-Control", "no-cache")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return false
                val bodyString = response.body?.string() ?: ""
                parseRemoteNoticeIfPresent(bodyString)
                val parsed = parseAppsJson(bodyString)
                if (parsed.isNotEmpty()) {
                    try {
                        catalogCacheFile.writeText(bodyString)
                    } catch (e: Exception) {
                        Log.w(TAG, "Could not write catalog cache: ${e.message}")
                    }
                    mergeAndSyncCatalog(parsed, skipGitHubSync = isBackendApi)
                    notifyNewAppsAndUpdatesIfNeeded(parsed)
                    true
                } else {
                    false
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Registry fetch failed for $url: ${e.message}")
            false
        }
    }

    private suspend fun mergeAndSyncCatalog(remoteApps: List<AppItem>, skipGitHubSync: Boolean = false) = withContext(Dispatchers.IO) {
        val mergedMap = mutableMapOf<String, AppItem>()

        // Always put Nox Store base app
        mergedMap[baseNoxStoreApp.packageName] = detectInstalledVersion(baseNoxStoreApp)

        // Add remote published apps
        for (remote in remoteApps) {
            mergedMap[remote.packageName] = detectInstalledVersion(remote)
        }

        // Add locally published apps only if not already present in the remote catalog
        for (local in loadLocalPublishedApps()) {
            if (local.packageName !in mergedMap) {
                mergedMap[local.packageName] = detectInstalledVersion(local)
            }
        }

        _apps.value = mergedMap.values.toList()

        // Backend /api/apps already enriches GitHub metadata; only hit GitHub directly on fallback
        if (!skipGitHubSync) {
            syncAllFromGitHub()
        } else {
            lastGitHubSyncMs = System.currentTimeMillis()
        }
    }

    /**
     * Publish or submit an app to the central registry.
     * - If Vercel Backend is configured, community developers submit to `/api/submit` (pending admin approval).
     * - If the Store Owner is signed in with GitHub OAuth and Vercel isn't configured, it commits directly to `apps.json`.
     */
    suspend fun publishApp(newApp: AppItem, devToken: String?): Result<String> = withContext(Dispatchers.IO) {
        try {
            // 1. Save locally in published_apps.json so developer can test on their own device
            val localList = loadLocalPublishedApps().toMutableList()
            localList.removeAll { it.packageName == newApp.packageName }
            localList.add(newApp)
            saveLocalPublishedApps(localList)

            // 2. Immediately update in-memory catalog
            val currentList = _apps.value.toMutableList()
            currentList.removeAll { it.packageName == newApp.packageName }
            currentList.add(detectInstalledVersion(newApp))
            _apps.value = currentList

            // 3. Submit online via Vercel Backend (works for ALL users without owner GitHub token)
            if (StoreBackendConfig.isConfigured(context)) {
                val submitRes = submitToVercelBackend(newApp)
                if (submitRes.isSuccess) {
                    val serverMsg = submitRes.getOrNull().orEmpty()
                    if (serverMsg.contains("Trusted", ignoreCase = true)) {
                        fetchRemoteCentralRegistry()
                    }
                    return@withContext Result.success(
                        serverMsg.ifBlank { "${newApp.name} submitted for Admin Approval!" }
                    )
                }
                return@withContext submitRes
            }

            // 4. Fallback: Direct commit if owner GitHub token is provided
            if (!devToken.isNullOrBlank()) {
                val committed = commitToGitHubRegistry(newApp, devToken)
                if (committed) {
                    return@withContext Result.success("${newApp.name} published live to GitHub Registry!")
                }
            }

            Result.success("${newApp.name} saved on this device only (Vercel Backend URL not configured yet).")
        } catch (e: Exception) {
            Log.e(TAG, "Error publishing app", e)
            Result.failure(e)
        }
    }

    private fun appItemToJson(app: AppItem): JSONObject {
        return JSONObject().apply {
            put("id", app.id)
            put("packageName", app.packageName)
            put("name", app.name)
            put("developer", app.developer)
            put("developerEmail", app.developerEmail)
            put("developerWebsite", app.developerWebsite)
            put("developerLocation", app.developerLocation)
            put("developerBio", app.developerBio)
            put("category", app.category)
            put("summary", app.summary)
            put("description", app.description)
            put("iconUrl", app.iconUrl)
            put("bannerUrl", app.bannerUrl)
            put("screenshots", JSONArray(app.screenshots))
            put("latestVersionCode", app.latestVersionCode)
            put("latestVersionName", app.latestVersionName)
            put("downloadUrl", app.downloadUrl)
            put("sizeBytes", app.sizeBytes)
            put("githubRepo", app.githubRepo)
            put("changelog", JSONArray(app.changelog))
            put("minSdk", app.minSdk)
            put("targetSdk", app.targetSdk)
            put("isFeatured", false)
            put("isSelfApp", false)
            put("releaseTrack", app.releaseTrack)
            put("publishedAt", if (app.publishedAt > 0L) app.publishedAt else System.currentTimeMillis())
            put("sha256", app.sha256)
        }
    }

    private fun submitToVercelBackend(app: AppItem): Result<String> {
        val url = "${StoreBackendConfig.getBaseUrl(context)}/api/submit"
        val devUsername = NoxStoreApp.instance.developerRepository.developerProfile.value?.username.orEmpty()
        val payload = appItemToJson(app).apply {
            put("submittedBy", app.developer)
            if (devUsername.isNotBlank()) put("submittedByUsername", devUsername)
        }
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "NoxStore/1.0.0")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        return client.newCall(req).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (res.isSuccessful) {
                val msg = try {
                    JSONObject(body).optString("message", "")
                } catch (_: Exception) {
                    ""
                }
                Result.success(msg.ifBlank { "${app.name} submitted for Admin Approval!" })
            } else {
                val msg = try {
                    JSONObject(body).optString("error", "HTTP ${res.code}")
                } catch (_: Exception) {
                    "HTTP ${res.code}"
                }
                Result.failure(Exception(msg))
            }
        }
    }

    private fun commitToGitHubRegistry(app: AppItem, token: String): Boolean {
        try {
            val getFileUrl = "https://api.github.com/repos/shahin0964/Nox-Store/contents/apps.json"
            val getReq = Request.Builder()
                .url(getFileUrl)
                .header("Authorization", "Bearer $token")
                .header("User-Agent", "NoxStore/1.0.0")
                .build()

            client.newCall(getReq).execute().use { response ->
                if (!response.isSuccessful) return false
                val body = response.body?.string() ?: ""
                val fileJson = JSONObject(body)
                val sha = fileJson.getString("sha")
                val contentBase64 = fileJson.getString("content").replace("\n", "")
                val decodedJson = String(Base64.decode(contentBase64, Base64.DEFAULT))

                val registryObj = JSONObject(decodedJson)
                val appsArray = registryObj.optJSONArray("apps") ?: JSONArray()

                var exists = false
                val newAppJson = appItemToJson(app)

                for (i in 0 until appsArray.length()) {
                    val existing = appsArray.getJSONObject(i)
                    if (existing.optString("packageName") == app.packageName) {
                        appsArray.put(i, newAppJson)
                        exists = true
                        break
                    }
                }
                if (!exists) {
                    appsArray.put(newAppJson)
                }

                registryObj.put("apps", appsArray)
                registryObj.put("lastUpdated", System.currentTimeMillis().toString())

                val updatedContent = registryObj.toString(2)
                val encodedUpdated = Base64.encodeToString(updatedContent.toByteArray(), Base64.NO_WRAP)

                val putBody = JSONObject().apply {
                    put("message", "feat(store): publish ${app.name} (${app.packageName})")
                    put("content", encodedUpdated)
                    put("sha", sha)
                }

                val putReq = Request.Builder()
                    .url(getFileUrl)
                    .header("Authorization", "Bearer $token")
                    .header("User-Agent", "NoxStore/1.0.0")
                    .put(putBody.toString().toRequestBody("application/json".toMediaType()))
                    .build()

                client.newCall(putReq).execute().use { putRes ->
                    return putRes.isSuccessful
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "GitHub Registry commit skipped or failed", e)
            return false
        }
    }

    private fun loadLocalPublishedApps(): List<AppItem> {
        if (!localPublishedFile.exists()) return emptyList()
        return try {
            val content = localPublishedFile.readText()
            parseAppsJson(content)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveLocalPublishedApps(apps: List<AppItem>) {
        try {
            val root = JSONObject()
            val array = JSONArray()
            apps.forEach { app ->
                val obj = JSONObject().apply {
                    put("id", app.id)
                    put("packageName", app.packageName)
                    put("name", app.name)
                    put("developer", app.developer)
                    put("developerEmail", app.developerEmail)
                    put("developerWebsite", app.developerWebsite)
                    put("developerLocation", app.developerLocation)
                    put("developerBio", app.developerBio)
                    put("category", app.category)
                    put("summary", app.summary)
                    put("description", app.description)
                    put("iconUrl", app.iconUrl)
                    put("bannerUrl", app.bannerUrl)
                    put("screenshots", JSONArray(app.screenshots))
                    put("latestVersionCode", app.latestVersionCode)
                    put("latestVersionName", app.latestVersionName)
                    put("downloadUrl", app.downloadUrl)
                    put("sizeBytes", app.sizeBytes)
                    put("githubRepo", app.githubRepo)
                    put("changelog", JSONArray(app.changelog))
                    put("minSdk", app.minSdk)
                    put("targetSdk", app.targetSdk)
                    put("isFeatured", app.isFeatured)
                    put("isSelfApp", app.isSelfApp)
                    put("sha256", app.sha256)
                }
                array.put(obj)
            }
            root.put("apps", array)
            localPublishedFile.writeText(root.toString(2))
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save local published apps", e)
        }
    }

    /**
     * Direct GitHub Sync Engine
     * Fetches real APK releases, download counts, stars, descriptions, and changelogs from GitHub API
     */
    fun syncAllFromGitHub(force: Boolean = false) {
        scope.launch {
            syncAllFromGitHubSync(force = force)
        }
    }

    suspend fun syncAllFromGitHubSync(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastGitHubSyncMs < 15 * 60_000L) {
            return
        }
        if (gitHubSyncMutex.isLocked) return
        gitHubSyncMutex.withLock {
            _isRefreshing.value = true
            try {
                val currentList = _apps.value.toMutableList()
                val indicesToSync = currentList.indices.filter {
                    !currentList[it].githubRepo.isNullOrBlank() && currentList[it].splitsUrl.isBlank()
                }

                // Bounded concurrency (4 at a time) + single StateFlow emission at the end
                for (batch in indicesToSync.chunked(4)) {
                    val results = coroutineScope {
                        batch.map { idx ->
                            async(Dispatchers.IO) {
                                val app = currentList[idx]
                                val repo = app.githubRepo ?: return@async idx to app
                                val updated = try {
                                    detectInstalledVersion(fetchRepoDetailsFromGitHub(repo, app))
                                } catch (e: Exception) {
                                    Log.w(TAG, "Error syncing $repo: ${e.message}")
                                    app
                                }
                                idx to updated
                            }
                        }.awaitAll()
                    }
                    for ((idx, updatedApp) in results) {
                        currentList[idx] = updatedApp
                    }
                }

                _apps.value = currentList.toList()
                lastGitHubSyncMs = System.currentTimeMillis()
                notifyUpdatesIfNeeded()
            } catch (e: Exception) {
                Log.e(TAG, "Failed syncing from GitHub", e)
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    private fun notifyNewAppsAndUpdatesIfNeeded(remoteApps: List<AppItem>) {
        if (!NoxStoreApp.instance.settingsRepository.settings.value.notifyOnUpdate) return
        val notifPrefs = context.getSharedPreferences("nox_store_notif", Context.MODE_PRIVATE)

        // 1. Notify when a brand-new app is launched on Nox Store
        val knownRaw = notifPrefs.getStringSet("known_packages", null)
        val remotePackages = remoteApps.map { it.packageName }.toSet()
        if (knownRaw == null) {
            notifPrefs.edit().putStringSet("known_packages", remotePackages).apply()
        } else {
            val newlyLaunched = remoteApps.filter { it.packageName !in knownRaw }
            if (newlyLaunched.isNotEmpty()) {
                newlyLaunched.take(3).forEach { app ->
                    NotificationHelper.showNewAppLaunched(context, app.name, app.packageName, app.developer)
                }
                notifPrefs.edit().putStringSet("known_packages", knownRaw + remotePackages).apply()
            }
        }

        // 2. Notify when updates are detected (avoid duplicate spam for same versions)
        notifyUpdatesIfNeeded()
    }

    private fun notifyUpdatesIfNeeded() {
        if (!NoxStoreApp.instance.settingsRepository.settings.value.notifyOnUpdate) return
        val notifPrefs = context.getSharedPreferences("nox_store_notif", Context.MODE_PRIVATE)
        val updates = _apps.value.filter { it.hasUpdate }
        if (updates.isNotEmpty()) {
            val updateSig = updates.sortedBy { it.packageName }
                .joinToString(",") { "${it.packageName}:${it.latestVersionCode}:${it.latestVersionName}" }
            if (notifPrefs.getString("last_updates_sig", "") != updateSig) {
                notifPrefs.edit().putString("last_updates_sig", updateSig).apply()
                NotificationHelper.showUpdatesAvailable(
                    context = context,
                    updateCount = updates.size,
                    appNames = updates.joinToString(", ") { it.name }
                )
            }
        }
    }

    private fun cleanOpt(obj: JSONObject, key: String, fallback: String = ""): String {
        if (!obj.has(key) || obj.isNull(key)) return fallback
        val v = obj.optString(key, fallback).trim()
        return if (v.equals("null", ignoreCase = true) || v.isBlank()) fallback else v
    }

    private fun parseRemoteNoticeIfPresent(jsonString: String) {
        try {
            val root = JSONObject(jsonString)
            if (!root.has("storeNotice")) return
            if (root.isNull("storeNotice")) {
                NoxStoreApp.instance.adminRepository.syncRemoteNotice(null)
                return
            }
            val noticeObj = root.optJSONObject("storeNotice") ?: return
            val message = cleanOpt(noticeObj, "message", "")
            if (message.isNotBlank()) {
                val notice = StoreNotice(
                    title = cleanOpt(noticeObj, "title", "STORE ANNOUNCEMENT"),
                    message = message,
                    type = cleanOpt(noticeObj, "type", "INFO")
                )
                NoxStoreApp.instance.adminRepository.syncRemoteNotice(notice)
                if (NoxStoreApp.instance.settingsRepository.settings.value.notifyOnUpdate) {
                    val notifPrefs = context.getSharedPreferences("nox_store_notif", Context.MODE_PRIVATE)
                    val sig = "${notice.title}|${notice.message}"
                    if (notifPrefs.getString("last_notice_sig", "") != sig) {
                        notifPrefs.edit().putString("last_notice_sig", sig).apply()
                        NotificationHelper.showStoreNoticeNotification(context, notice.title, notice.message)
                    }
                }
            } else {
                NoxStoreApp.instance.adminRepository.syncRemoteNotice(null)
            }
        } catch (_: Exception) {}
    }

    private suspend fun fetchRepoDetailsFromGitHub(repo: String, baseApp: AppItem): AppItem = withContext(Dispatchers.IO) {
        var realStars = baseApp.realStars
        var description = baseApp.description
        var summary = baseApp.summary
        var defaultBranch = "main"

        val devToken = NoxStoreApp.instance.developerRepository.developerProfile.value?.token

        // 1. Fetch Repository Info (Stars, Repo Description, Default Branch)
        try {
            val repoReq = Request.Builder()
                .url("https://api.github.com/repos/$repo")
                .header("User-Agent", "NoxStore/1.0.0")
                .apply { if (!devToken.isNullOrBlank()) header("Authorization", "Bearer $devToken") }
                .build()

            client.newCall(repoReq).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: ""
                    val json = JSONObject(body)
                    realStars = json.optInt("stargazers_count", 0)
                    defaultBranch = cleanOpt(json, "default_branch", "main")
                    val desc = cleanOpt(json, "description", "")
                    if (desc.isNotBlank()) {
                        description = desc
                        summary = desc
                    }
                }
            }
        } catch (_: Exception) {}

        // 2. Fetch Latest Release Info
        var latestVersionCode = baseApp.latestVersionCode
        var latestVersionName = baseApp.latestVersionName
        var downloadUrl = baseApp.downloadUrl
        var sizeBytes = baseApp.sizeBytes
        var sha256 = baseApp.sha256
        var realDownloads = 0L
        val changelog = mutableListOf<String>()

        try {
            // GitHub's /releases/latest never returns pre-releases, so Beta apps would get the
            // old stable APK. Also, for Nox Store itself, ignore `build-*` releases hosted in this repo.
            val useListQuery = baseApp.isBeta || baseApp.isSelfApp || repo.equals("shahin0964/Nox-Store", ignoreCase = true)
            val releaseUrl = if (useListQuery) {
                "https://api.github.com/repos/$repo/releases?per_page=10"
            } else {
                "https://api.github.com/repos/$repo/releases/latest"
            }
            val releaseReq = Request.Builder()
                .url(releaseUrl)
                .header("User-Agent", "NoxStore/1.0.0")
                .apply { if (!devToken.isNullOrBlank()) header("Authorization", "Bearer $devToken") }
                .build()

            client.newCall(releaseReq).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: ""
                    val json: JSONObject = if (useListQuery) {
                        val arr = JSONArray(body)
                        var picked: JSONObject? = null
                        for (r in 0 until arr.length()) {
                            val rel = arr.getJSONObject(r)
                            if (rel.optBoolean("draft", false)) continue
                            val tag = rel.optString("tag_name", "")
                            if (tag.startsWith("build-", ignoreCase = true)) continue
                            if (!baseApp.isBeta && rel.optBoolean("prerelease", false)) continue
                            picked = rel
                            break
                        }
                        picked ?: return@use
                    } else {
                        JSONObject(body)
                    }

                    val tagName = cleanOpt(json, "tag_name", "").removePrefix("v")
                    if (tagName.isNotBlank()) {
                        latestVersionName = tagName
                        // NOTE: the tag is NOT the APK versionCode (v1.0.12 != versionCode 12).
                        // Deriving it here caused endless re-downloads. The real code is read
                        // from the APK after download (ReleaseTracker); until then we compare names.
                    }

                    val releaseBody = cleanOpt(json, "body", "")
                    if (releaseBody.isNotBlank()) {
                        changelog.clear()
                        releaseBody.lines().forEach { line ->
                            val trimmed = line.trim()
                            if (trimmed.startsWith("*") || trimmed.startsWith("-")) {
                                changelog.add(trimmed.removePrefix("*").removePrefix("-").trim())
                            }
                        }
                    }

                    val assets = json.optJSONArray("assets") ?: JSONArray()
                    var apkFound = false
                    for (j in 0 until assets.length()) {
                        val asset = assets.getJSONObject(j)
                        val assetName = asset.optString("name", "")
                        val assetDownloads = asset.optLong("download_count", 0L)
                        realDownloads += assetDownloads

                        if (assetName.endsWith(".apk", ignoreCase = true)) {
                            if (!apkFound || assetName.contains("latest", ignoreCase = true)) {
                                val assetUrl = asset.getString("browser_download_url")
                                // GitHub exposes "digest": "sha256:<hex>" for release assets.
                                val assetDigest = asset.optString("digest", "")
                                    .removePrefix("sha256:")
                                    .trim()
                                    .lowercase()
                                sha256 = when {
                                    assetDigest.length == 64 -> assetDigest
                                    assetUrl == baseApp.downloadUrl -> baseApp.sha256
                                    else -> "" // different file, unknown hash -> don't fail verification
                                }
                                downloadUrl = assetUrl
                                sizeBytes = asset.optLong("size", sizeBytes)
                                apkFound = true
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {}

        // 3. Extract Play Store-style screenshots from README.md if not already provided
        val resolvedScreenshots = if (baseApp.screenshots.isNotEmpty()) {
            baseApp.screenshots
        } else {
            DeveloperRepository.fetchScreenshotsFromReadme(client, repo, defaultBranch)
        }

        // 4. Resolve real package name from repo build.gradle if catalog has a placeholder package
        val ownerPrefix = "com.${repo.substringBefore("/").lowercase()}."
        val resolvedPkg = if (baseApp.packageName.startsWith(ownerPrefix)) {
            DeveloperRepository.fetchPackageNameFromRepo(client, repo, defaultBranch) ?: baseApp.packageName
        } else {
            baseApp.packageName
        }

        return@withContext baseApp.copy(
            packageName = resolvedPkg,
            latestVersionCode = latestVersionCode,
            latestVersionName = latestVersionName,
            downloadUrl = downloadUrl,
            sizeBytes = sizeBytes,
            sha256 = sha256,
            realStars = realStars,
            realDownloads = realDownloads,
            description = description,
            summary = summary,
            screenshots = resolvedScreenshots,
            changelog = if (changelog.isNotEmpty()) changelog else baseApp.changelog
        )
    }

    private fun detectInstalledVersion(app: AppItem): AppItem =
        ReleaseTracker.annotate(context, detectInstalledVersionRaw(app))

    private fun detectInstalledVersionRaw(app: AppItem): AppItem {
        val pm = context.packageManager
        // 1. Try exact package name
        try {
            val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(app.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(app.packageName, 0)
            }

            val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                packageInfo.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                packageInfo.versionCode
            }

            return app.copy(
                installedVersionCode = vCode,
                installedVersionName = packageInfo.versionName
            )
        } catch (e: PackageManager.NameNotFoundException) {
            // Not found by exact packageName, try fallback below
        } catch (e: Exception) {
            Log.e(TAG, "Error checking package info for ${app.packageName}", e)
        }

        // 2. Fallback: Search all installed packages by app label or package sub-string
        try {
            val installedPackages = pm.getInstalledPackages(0)
            val cleanAppName = app.name.replace(" ", "").replace("-", "").lowercase()

            for (pkg in installedPackages) {
                val appInfo = pkg.applicationInfo ?: continue
                val pkgName = pkg.packageName.lowercase()
                val label = try {
                    pm.getApplicationLabel(appInfo).toString().trim().lowercase()
                } catch (e: Exception) { "" }

                val repoSlug = app.githubRepo?.substringAfter("/")?.replace("-", "")?.replace("_", "")?.lowercase()
                val isMatch = (label.isNotBlank() && label == app.name.trim().lowercase()) ||
                        (label.isNotBlank() && label == cleanAppName) ||
                        (cleanAppName.length >= 4 && pkgName.contains(cleanAppName)) ||
                        (!repoSlug.isNullOrBlank() && pkgName.contains(repoSlug))

                if (isMatch) {
                    val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        pkg.longVersionCode.toInt()
                    } else {
                        @Suppress("DEPRECATION")
                        pkg.versionCode
                    }
                    Log.d(TAG, "Matched installed app '${app.name}' with actual package '${pkg.packageName}'")
                    return app.copy(
                        packageName = pkg.packageName,
                        installedVersionCode = vCode,
                        installedVersionName = pkg.versionName
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Fallback package detection error", e)
        }

        return app.copy(
            installedVersionCode = null,
            installedVersionName = null
        )
    }

    private fun parseAppsJson(jsonString: String): List<AppItem> {
        val list = mutableListOf<AppItem>()
        try {
            val root = JSONObject(jsonString)
            val appsArray = root.optJSONArray("apps") ?: JSONArray()
            for (i in 0 until appsArray.length()) {
                val obj = appsArray.getJSONObject(i)
                val changelogList = mutableListOf<String>()
                val clArray = obj.optJSONArray("changelog")
                if (clArray != null) {
                    for (j in 0 until clArray.length()) {
                        changelogList.add(clArray.getString(j))
                    }
                }

                val screenshotsList = mutableListOf<String>()
                val scArray = obj.optJSONArray("screenshots")
                if (scArray != null) {
                    for (k in 0 until scArray.length()) {
                        screenshotsList.add(scArray.getString(k))
                    }
                }

                val ghRepo = cleanOpt(obj, "githubRepo", "").ifBlank { null }
                val ghOwner = ghRepo?.substringBefore("/") ?: ""
                val rawDev = cleanOpt(obj, "developer", "")
                val devName = rawDev.ifBlank { ghOwner.ifBlank { "Nox Developer" } }
                val isSelf = obj.optBoolean("isSelfApp", false)
                val adminRepo = AdminRepository(context)
                val badge = adminRepo.getDeveloperBadge(ghOwner.ifBlank { devName })

                list.add(
                    AppItem(
                        id = obj.optString("id", obj.optString("packageName")),
                        packageName = obj.getString("packageName"),
                        name = obj.getString("name"),
                        developer = devName,
                        developerEmail = cleanOpt(obj, "developerEmail", ""),
                        developerWebsite = cleanOpt(obj, "developerWebsite", ""),
                        developerLocation = cleanOpt(obj, "developerLocation", ""),
                        developerBio = cleanOpt(obj, "developerBio", ""),
                        category = cleanOpt(obj, "category", "Tools"),
                        summary = cleanOpt(obj, "summary", ""),
                        description = cleanOpt(obj, "description", ""),
                        iconUrl = cleanOpt(obj, "iconUrl", ""),
                        bannerUrl = cleanOpt(obj, "bannerUrl", ""),
                        screenshots = screenshotsList,
                        latestVersionCode = obj.optInt("latestVersionCode", 1),
                        latestVersionName = cleanOpt(obj, "latestVersionName", "1.0.0"),
                        downloadUrl = obj.getString("downloadUrl"),
                        sizeBytes = obj.optLong("sizeBytes", 0L),
                        realStars = obj.optInt("realStars", 0),
                        realDownloads = obj.optLong("realDownloads", 0L),
                        githubRepo = ghRepo,
                        changelog = changelogList,
                        minSdk = obj.optInt("minSdk", 26),
                        targetSdk = obj.optInt("targetSdk", 35),
                        isFeatured = obj.optBoolean("isFeatured", false),
                        isSelfApp = isSelf,
                        isDevVerified = obj.optBoolean("isDevVerified", isSelf || badge.isVerified),
                        devBadgeLevel = cleanOpt(obj, "devBadgeLevel", if (isSelf) "Store Founder" else badge.level),
                        releaseDate = cleanOpt(obj, "releaseDate", "Recent"),
                        releaseTrack = cleanOpt(obj, "releaseTrack", "production").lowercase(),
                        publishedAt = obj.optLong("publishedAt", 0L),
                        sha256 = cleanOpt(obj, "sha256", "").lowercase(),
                        splitsUrl = cleanOpt(obj, "splitsUrl", ""),
                        splitsSha256 = cleanOpt(obj, "splitsSha256", "").lowercase(),
                        splitsManifestUrl = cleanOpt(obj, "splitsManifestUrl", "")
                    )
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "JSON parsing error", e)
        }
        return list
    }

    companion object {
        private const val TAG = "AppsRepository"
        const val DEFAULT_REGISTRY_URL = "https://raw.githubusercontent.com/shahin0964/Nox-Store/main/apps.json"

        // The single official base self-updating app in Nox Store
        val baseNoxStoreApp = AppItem(
            id = "nox_store",
            packageName = "com.nox.store",
            name = "Nox Store",
            developer = "Nox Studios",
            category = "Tools",
            summary = "Autonomous Android App Store with background updates",
            description = "Nox Store is an open application marketplace featuring automated background updates and direct GitHub releases publishing.",
            iconUrl = "https://raw.githubusercontent.com/shahin0964/Nox-Store/main/app/src/main/res/drawable/ic_launcher_foreground.xml",
            bannerUrl = "https://images.unsplash.com/photo-1618005182384-a83a8bd57fbe?w=800&q=80",
            screenshots = emptyList(),
            latestVersionCode = 4,
            latestVersionName = "1.0.4",
            downloadUrl = "https://github.com/shahin0964/Nox-Store/releases/download/v1.0.4/NoxStore-latest.apk",
            sizeBytes = 12_127_122L,
            realStars = 0,
            realDownloads = 0L,
            githubRepo = "shahin0964/Nox-Store",
            changelog = listOf(
                "Autonomous self-updating store architecture",
                "Option A: GitHub-powered central registry",
                "Developer Studio with 1-click GitHub publishing"
            ),
            isFeatured = true,
            isSelfApp = true,
            isDevVerified = true,
            devBadgeLevel = "Store Founder"
        )
    }
}
