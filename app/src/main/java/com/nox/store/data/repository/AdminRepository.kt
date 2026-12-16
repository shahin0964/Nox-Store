package com.nox.store.data.repository

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import android.util.Log
import com.nox.store.data.model.AppItem
import com.nox.store.data.model.AppReportItem
import com.nox.store.data.model.DeveloperBadgeData
import com.nox.store.data.model.OwnerRepoItem
import com.nox.store.data.model.RegisteredDeveloper
import com.nox.store.data.model.StoreNotice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class AdminRepository(private val context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("nox_store_admin", Context.MODE_PRIVATE)

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val _storeNotice = MutableStateFlow<StoreNotice?>(loadSavedNotice())
    val storeNotice: StateFlow<StoreNotice?> = _storeNotice.asStateFlow()

    private val _badgesMap = MutableStateFlow<Map<String, DeveloperBadgeData>>(loadBadges())
    val badgesMap: StateFlow<Map<String, DeveloperBadgeData>> = _badgesMap.asStateFlow()

    private val _pendingApps = MutableStateFlow<List<AppItem>>(emptyList())
    val pendingApps: StateFlow<List<AppItem>> = _pendingApps.asStateFlow()

    private val _registeredDevelopers = MutableStateFlow<List<RegisteredDeveloper>>(emptyList())
    val registeredDevelopers: StateFlow<List<RegisteredDeveloper>> = _registeredDevelopers.asStateFlow()

    private val _appReports = MutableStateFlow<List<AppReportItem>>(emptyList())
    val appReports: StateFlow<List<AppReportItem>> = _appReports.asStateFlow()

    private val _ownerRepos = MutableStateFlow<List<OwnerRepoItem>>(emptyList())
    val ownerRepos: StateFlow<List<OwnerRepoItem>> = _ownerRepos.asStateFlow()

    fun isOwner(username: String?): Boolean {
        if (username.isNullOrBlank()) return false
        return username.trim().equals(OWNER_USERNAME, ignoreCase = true)
    }

    private fun loadSavedNotice(): StoreNotice? {
        val raw = prefs.getString(KEY_STORE_NOTICE, null)?.trim()
        if (raw.isNullOrBlank()) return null
        return try {
            if (raw.startsWith("{")) {
                val json = JSONObject(raw)
                val msg = json.optString("message", "").trim()
                if (msg.isBlank()) null
                else StoreNotice(
                    title = json.optString("title", "STORE ANNOUNCEMENT").ifBlank { "STORE ANNOUNCEMENT" },
                    message = msg,
                    type = json.optString("type", "INFO").ifBlank { "INFO" }
                )
            } else {
                StoreNotice(title = "STORE ANNOUNCEMENT", message = raw, type = "INFO")
            }
        } catch (_: Exception) {
            StoreNotice(title = "STORE ANNOUNCEMENT", message = raw, type = "INFO")
        }
    }

    fun setStoreNotice(notice: StoreNotice?) {
        val cleanMsg = notice?.message?.trim()
        if (notice == null || cleanMsg.isNullOrBlank()) {
            prefs.edit().remove(KEY_STORE_NOTICE).apply()
            _storeNotice.value = null
            return
        }
        val normalized = StoreNotice(
            title = notice.title.trim().ifBlank { "STORE ANNOUNCEMENT" },
            message = cleanMsg,
            type = notice.type.trim().ifBlank { "INFO" }
        )
        val json = JSONObject().apply {
            put("title", normalized.title)
            put("message", normalized.message)
            put("type", normalized.type)
        }
        prefs.edit().putString(KEY_STORE_NOTICE, json.toString()).apply()
        _storeNotice.value = normalized
    }

    fun syncRemoteNotice(remoteNotice: StoreNotice?) {
        if (remoteNotice != null && remoteNotice.message.isNotBlank()) {
            setStoreNotice(remoteNotice)
        } else if (remoteNotice == null && _storeNotice.value != null) {
            // Keep local notice only if remote explicitly has null? Better sync remote clearing:
            setStoreNotice(null)
        }
    }

    suspend fun publishNoticeToGitHub(notice: StoreNotice?, token: String?): Result<Boolean> = withContext(Dispatchers.IO) {
        setStoreNotice(notice)

        // Prefer Vercel Backend API if configured (works with either owner OAuth token or Admin Secret)
        if (StoreBackendConfig.isConfigured(context)) {
            val res = publishNoticeToVercel(notice, token)
            if (res.isSuccess) return@withContext res
            if (token.isNullOrBlank()) return@withContext res
        }

        if (token.isNullOrBlank()) {
            return@withContext Result.success(false) // Saved locally only
        }

        try {
            val getFileUrl = "https://api.github.com/repos/shahin0964/Nox-Store/contents/apps.json"
            val getReq = Request.Builder()
                .url(getFileUrl)
                .header("Authorization", "Bearer $token")
                .header("User-Agent", "NoxStore/1.0.0")
                .build()

            client.newCall(getReq).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception("GitHub API error: HTTP ${response.code}"))
                }
                val body = response.body?.string() ?: ""
                val fileJson = JSONObject(body)
                val sha = fileJson.getString("sha")
                val contentBase64 = fileJson.getString("content").replace("\n", "")
                val decodedJson = String(Base64.decode(contentBase64, Base64.DEFAULT))

                val registryObj = JSONObject(decodedJson)
                if (notice != null && notice.message.isNotBlank()) {
                    val noticeJson = JSONObject().apply {
                        put("title", notice.title.trim().ifBlank { "STORE ANNOUNCEMENT" })
                        put("message", notice.message.trim())
                        put("type", notice.type.trim().ifBlank { "INFO" })
                    }
                    registryObj.put("storeNotice", noticeJson)
                } else {
                    registryObj.remove("storeNotice")
                }
                registryObj.put("lastUpdated", System.currentTimeMillis().toString())

                val updatedContent = registryObj.toString(2)
                val encodedUpdated = Base64.encodeToString(updatedContent.toByteArray(), Base64.NO_WRAP)

                val commitMsg = if (notice != null && notice.message.isNotBlank()) {
                    "chore(admin): update store notice banner"
                } else {
                    "chore(admin): clear store notice banner"
                }

                val putBody = JSONObject().apply {
                    put("message", commitMsg)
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
                    if (!putRes.isSuccessful) {
                        return@withContext Result.failure(Exception("Failed pushing notice: HTTP ${putRes.code}"))
                    }
                }
                Result.success(true)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed publishing notice to GitHub", e)
            Result.failure(e)
        }
    }

    private fun buildAdminRequestBuilder(url: String, ownerToken: String?): Request.Builder {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", "NoxStore/1.0.0")
        if (!ownerToken.isNullOrBlank()) {
            builder.header("Authorization", "Bearer $ownerToken")
        }
        val secret = StoreBackendConfig.getAdminSecret(context)
        if (secret.isNotBlank()) {
            builder.header("x-admin-secret", secret)
        }
        return builder
    }

    private fun publishNoticeToVercel(notice: StoreNotice?, ownerToken: String?): Result<Boolean> {
        return try {
            val baseUrl = StoreBackendConfig.getBaseUrl(context)
            val payload = JSONObject().apply {
                if (notice == null || notice.message.isBlank()) {
                    put("clear", true)
                    put("message", "")
                } else {
                    put("title", notice.title.trim().ifBlank { "STORE ANNOUNCEMENT" })
                    put("message", notice.message.trim())
                    put("type", notice.type.trim().ifBlank { "INFO" })
                }
            }
            val req = buildAdminRequestBuilder("$baseUrl/api/admin/notice", ownerToken)
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(req).execute().use { res ->
                if (res.isSuccessful) {
                    Result.success(true)
                } else {
                    val errText = res.body?.string().orEmpty()
                    Result.failure(Exception("Vercel admin notice error (${res.code}): $errText"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchPendingApps(ownerToken: String?): Result<List<AppItem>> = withContext(Dispatchers.IO) {
        if (!StoreBackendConfig.isConfigured(context)) {
            return@withContext Result.failure(Exception("Vercel Backend URL is not configured yet."))
        }
        try {
            val baseUrl = StoreBackendConfig.getBaseUrl(context)
            val req = buildAdminRequestBuilder("$baseUrl/api/admin/pending", ownerToken).build()
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    val msg = try { JSONObject(body).optString("error", "HTTP ${res.code}") } catch (_: Exception) { "HTTP ${res.code}" }
                    return@withContext Result.failure(Exception(msg))
                }
                val json = JSONObject(body)
                val arr = json.optJSONArray("apps") ?: JSONArray()
                val list = mutableListOf<AppItem>()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val screenshots = mutableListOf<String>()
                    val ssArr = obj.optJSONArray("screenshots")
                    if (ssArr != null) {
                        for (j in 0 until ssArr.length()) {
                            ssArr.optString(j).takeIf { it.isNotBlank() }?.let { screenshots.add(it) }
                        }
                    }
                    val changelog = mutableListOf<String>()
                    val clArr = obj.optJSONArray("changelog")
                    if (clArr != null) {
                        for (j in 0 until clArr.length()) {
                            clArr.optString(j).takeIf { it.isNotBlank() }?.let { changelog.add(it) }
                        }
                    }
                    list.add(
                        AppItem(
                            id = obj.optString("id", obj.optString("packageName")),
                            packageName = obj.optString("packageName"),
                            name = obj.optString("name", "Unknown App"),
                            developer = obj.optString("developer", "Developer"),
                            developerEmail = obj.optString("developerEmail", ""),
                            developerWebsite = obj.optString("developerWebsite", ""),
                            developerLocation = obj.optString("developerLocation", ""),
                            developerBio = obj.optString("developerBio", ""),
                            category = obj.optString("category", "Tools"),
                            summary = obj.optString("summary", ""),
                            description = obj.optString("description", ""),
                            iconUrl = obj.optString("iconUrl", ""),
                            bannerUrl = obj.optString("bannerUrl", ""),
                            screenshots = screenshots,
                            latestVersionCode = obj.optInt("latestVersionCode", 1),
                            latestVersionName = obj.optString("latestVersionName", "1.0.0"),
                            downloadUrl = obj.optString("downloadUrl", ""),
                            sizeBytes = obj.optLong("sizeBytes", 0L),
                            githubRepo = obj.optString("githubRepo", ""),
                            changelog = changelog,
                            minSdk = obj.optInt("minSdk", 26),
                            targetSdk = obj.optInt("targetSdk", 35),
                            sha256 = obj.optString("sha256", "")
                        )
                    )
                }
                _pendingApps.value = list
                Result.success(list)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to fetch pending apps", e)
            Result.failure(e)
        }
    }

    suspend fun decidePendingApp(
        packageName: String,
        approve: Boolean,
        ownerToken: String?
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        if (!StoreBackendConfig.isConfigured(context)) {
            return@withContext Result.failure(Exception("Vercel Backend URL is not configured."))
        }
        try {
            val baseUrl = StoreBackendConfig.getBaseUrl(context)
            val payload = JSONObject().apply {
                put("packageName", packageName)
                put("action", if (approve) "approve" else "reject")
            }
            val req = buildAdminRequestBuilder("$baseUrl/api/admin/decision", ownerToken)
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    val msg = try { JSONObject(body).optString("error", "HTTP ${res.code}") } catch (_: Exception) { "HTTP ${res.code}" }
                    return@withContext Result.failure(Exception(msg))
                }
                _pendingApps.value = _pendingApps.value.filterNot { it.packageName == packageName }
                Result.success(true)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed deciding pending app", e)
            Result.failure(e)
        }
    }

    suspend fun fetchRegisteredDevelopers(ownerToken: String?): Result<List<RegisteredDeveloper>> = withContext(Dispatchers.IO) {
        if (!StoreBackendConfig.isConfigured(context)) {
            return@withContext Result.failure(Exception("Vercel Backend URL is not configured."))
        }
        try {
            val baseUrl = StoreBackendConfig.getBaseUrl(context)
            val req = buildAdminRequestBuilder("$baseUrl/api/admin/developers", ownerToken).build()
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    val msg = try { JSONObject(body).optString("error", "HTTP ${res.code}") } catch (_: Exception) { "HTTP ${res.code}" }
                    return@withContext Result.failure(Exception(msg))
                }
                val arr = JSONObject(body).optJSONArray("developers") ?: JSONArray()
                val list = mutableListOf<RegisteredDeveloper>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val dev = RegisteredDeveloper(
                        username = o.optString("username"),
                        displayName = o.optString("displayName", ""),
                        studioName = o.optString("studioName", ""),
                        avatarUrl = o.optString("avatarUrl", ""),
                        email = o.optString("email", ""),
                        website = o.optString("website", ""),
                        location = o.optString("location", ""),
                        bio = o.optString("bio", ""),
                        publicRepos = o.optInt("publicRepos", 0),
                        isVerified = o.optBoolean("isVerified", false),
                        badgeLevel = o.optString("badgeLevel", "Starter"),
                        isBanned = o.optBoolean("isBanned", false),
                        isTrusted = o.optBoolean("isTrusted", false),
                        joinedAt = o.optLong("joinedAt", 0L),
                        lastActiveAt = o.optLong("lastActiveAt", 0L)
                    )
                    list.add(dev)
                }
                _registeredDevelopers.value = list
                Result.success(list)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to fetch registered developers", e)
            Result.failure(e)
        }
    }

    suspend fun updateDeveloperControl(
        username: String,
        isVerified: Boolean,
        badgeLevel: String,
        isBanned: Boolean,
        isTrusted: Boolean,
        ownerToken: String?,
        removeApps: Boolean = false
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        setDeveloperBadge(username, isVerified, badgeLevel)
        if (!StoreBackendConfig.isConfigured(context)) {
            return@withContext Result.success(true)
        }
        try {
            val baseUrl = StoreBackendConfig.getBaseUrl(context)
            val payload = JSONObject().apply {
                put("username", username)
                put("isVerified", isVerified)
                put("badgeLevel", badgeLevel)
                put("isBanned", isBanned)
                put("isTrusted", isTrusted)
                put("removeApps", removeApps)
            }
            val req = buildAdminRequestBuilder("$baseUrl/api/admin/developers", ownerToken)
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    val msg = try { JSONObject(body).optString("error", "HTTP ${res.code}") } catch (_: Exception) { "HTTP ${res.code}" }
                    return@withContext Result.failure(Exception(msg))
                }
                _registeredDevelopers.value = _registeredDevelopers.value.map {
                    if (it.username.equals(username, ignoreCase = true)) {
                        it.copy(
                            isVerified = isVerified,
                            badgeLevel = badgeLevel,
                            isBanned = isBanned,
                            isTrusted = isTrusted
                        )
                    } else it
                }
                Result.success(true)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed updating developer control", e)
            Result.failure(e)
        }
    }

    suspend fun manageLiveApp(
        packageName: String,
        action: String,
        ownerToken: String?
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        if (!StoreBackendConfig.isConfigured(context)) {
            return@withContext Result.failure(Exception("Vercel Backend URL is not configured."))
        }
        try {
            val baseUrl = StoreBackendConfig.getBaseUrl(context)
            val payload = JSONObject().apply {
                put("packageName", packageName)
                put("action", action)
            }
            val req = buildAdminRequestBuilder("$baseUrl/api/admin/app-manage", ownerToken)
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    val msg = try { JSONObject(body).optString("error", "HTTP ${res.code}") } catch (_: Exception) { "HTTP ${res.code}" }
                    return@withContext Result.failure(Exception(msg))
                }
                Result.success(true)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed managing live app", e)
            Result.failure(e)
        }
    }

    suspend fun fetchOwnerRepos(ownerToken: String?): Result<List<OwnerRepoItem>> = withContext(Dispatchers.IO) {
        if (!StoreBackendConfig.isConfigured(context)) {
            return@withContext Result.failure(Exception("Vercel Backend URL is not configured."))
        }
        try {
            val baseUrl = StoreBackendConfig.getBaseUrl(context)
            val req = buildAdminRequestBuilder("$baseUrl/api/admin/app-manage?action=repos", ownerToken).build()
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    val msg = try { JSONObject(body).optString("error", "HTTP ${res.code}") } catch (_: Exception) { "HTTP ${res.code}" }
                    return@withContext Result.failure(Exception(msg))
                }
                val arr = JSONObject(body).optJSONArray("repos") ?: JSONArray()
                val list = buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        add(
                            OwnerRepoItem(
                                fullName = o.optString("fullName"),
                                name = o.optString("name"),
                                description = o.optString("description"),
                                pushedAt = o.optString("pushedAt"),
                                isPrivate = o.optBoolean("isPrivate", false),
                                isPublished = o.optBoolean("isPublished", false),
                                publishedAppName = o.optString("publishedAppName"),
                                publishedVersion = o.optString("publishedVersion"),
                                releaseTag = o.optString("releaseTag"),
                                hasAab = o.optBoolean("hasAab", false),
                                aabName = o.optString("aabName"),
                                aabUrl = o.optString("aabUrl"),
                                aabAssetId = o.optLong("aabAssetId", 0L),
                                hasNewUpdate = o.optBoolean("hasNewUpdate", false)
                            )
                        )
                    }
                }
                _ownerRepos.value = list
                Result.success(list)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed fetching owner repos", e)
            Result.failure(e)
        }
    }

    suspend fun triggerBuildEngineFromAab(
        sourceRepo: String,
        aabUrl: String = "",
        appName: String = "",
        category: String = "Tools",
        releaseTrack: String = "production",
        summary: String = "",
        ownerToken: String?
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        if (!StoreBackendConfig.isConfigured(context)) {
            return@withContext Result.failure(Exception("Vercel Backend URL is not configured."))
        }
        try {
            val baseUrl = StoreBackendConfig.getBaseUrl(context)
            val payload = JSONObject().apply {
                put("action", "build_aab")
                put("sourceRepo", sourceRepo.trim())
                put("aabUrl", aabUrl.trim())
                put("appName", appName.trim())
                put("category", category.trim().ifBlank { "Tools" })
                put("releaseTrack", releaseTrack.trim().ifBlank { "production" })
                put("summary", summary.trim())
            }
            val req = buildAdminRequestBuilder("$baseUrl/api/admin/app-manage", ownerToken)
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    val msg = try { JSONObject(body).optString("error", "HTTP ${res.code}") } catch (_: Exception) { "HTTP ${res.code}" }
                    return@withContext Result.failure(Exception(msg))
                }
                Result.success(true)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed triggering Nox Build Engine", e)
            Result.failure(e)
        }
    }

    suspend fun fetchAppReports(ownerToken: String?): Result<List<AppReportItem>> = withContext(Dispatchers.IO) {
        if (!StoreBackendConfig.isConfigured(context)) {
            return@withContext Result.failure(Exception("Vercel Backend URL is not configured."))
        }
        try {
            val baseUrl = StoreBackendConfig.getBaseUrl(context)
            val req = buildAdminRequestBuilder("$baseUrl/api/report", ownerToken).build()
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    val msg = try { JSONObject(body).optString("error", "HTTP ${res.code}") } catch (_: Exception) { "HTTP ${res.code}" }
                    return@withContext Result.failure(Exception(msg))
                }
                val arr = JSONObject(body).optJSONArray("reports") ?: JSONArray()
                val list = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    AppReportItem(
                        id = o.optString("id"),
                        packageName = o.optString("packageName"),
                        appName = o.optString("appName"),
                        reason = o.optString("reason"),
                        details = o.optString("details", ""),
                        createdAt = o.optLong("createdAt", 0L)
                    )
                }
                _appReports.value = list
                Result.success(list)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun dismissAppReport(reportId: String, ownerToken: String?): Result<Boolean> = withContext(Dispatchers.IO) {
        if (!StoreBackendConfig.isConfigured(context)) return@withContext Result.failure(Exception("Not configured"))
        try {
            val baseUrl = StoreBackendConfig.getBaseUrl(context)
            val payload = JSONObject().apply {
                put("action", "dismiss")
                put("id", reportId)
            }
            val req = buildAdminRequestBuilder("$baseUrl/api/report", ownerToken)
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@withContext Result.failure(Exception("HTTP ${res.code}"))
                _appReports.value = _appReports.value.filterNot { it.id == reportId }
                Result.success(true)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun setDeveloperBadge(username: String, isVerified: Boolean, level: String) {
        val current = _badgesMap.value.toMutableMap()
        val data = DeveloperBadgeData(
            username = username,
            isVerified = isVerified,
            level = level
        )
        current[username.lowercase()] = data
        saveBadges(current)
        _badgesMap.value = current
    }

    fun getDeveloperBadge(username: String): DeveloperBadgeData {
        if (isOwner(username)) {
            return DeveloperBadgeData(
                username = username,
                isVerified = true,
                level = "Store Founder"
            )
        }
        return _badgesMap.value[username.lowercase()] ?: DeveloperBadgeData(
            username = username,
            isVerified = false,
            level = "Starter"
        )
    }

    private fun loadBadges(): Map<String, DeveloperBadgeData> {
        val raw = prefs.getString(KEY_BADGES_JSON, null) ?: return emptyMap()
        val map = mutableMapOf<String, DeveloperBadgeData>()
        try {
            val json = JSONObject(raw)
            val keys = json.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val obj = json.getJSONObject(key)
                map[key.lowercase()] = DeveloperBadgeData(
                    username = obj.getString("username"),
                    isVerified = obj.optBoolean("isVerified", false),
                    level = obj.optString("level", "Starter")
                )
            }
        } catch (_: Exception) {}
        return map
    }

    private fun saveBadges(map: Map<String, DeveloperBadgeData>) {
        try {
            val json = JSONObject()
            map.forEach { (key, data) ->
                val obj = JSONObject().apply {
                    put("username", data.username)
                    put("isVerified", data.isVerified)
                    put("level", data.level)
                }
                json.put(key.lowercase(), obj)
            }
            prefs.edit().putString(KEY_BADGES_JSON, json.toString()).apply()
        } catch (_: Exception) {}
    }

    companion object {
        private const val TAG = "AdminRepository"
        const val OWNER_USERNAME = "shahin0964"
        private const val KEY_STORE_NOTICE = "admin_store_notice"
        private const val KEY_BADGES_JSON = "admin_badges_json"
    }
}
