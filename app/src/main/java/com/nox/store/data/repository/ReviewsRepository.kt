package com.nox.store.data.repository

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.nox.store.data.model.Review
import com.nox.store.data.model.ReviewSummary
import com.nox.store.data.model.ReviewsState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.TimeUnit

/** Where reviews are stored. Swap implementations without touching the UI. */
interface ReviewBackend {
    suspend fun fetchReviews(packageName: String): List<Review>
    suspend fun submitReview(review: Review): Boolean
}

/** Default: reviews saved on this device only (works with no database). */
class LocalReviewBackend(context: Context) : ReviewBackend {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("nox_store_reviews", Context.MODE_PRIVATE)

    override suspend fun fetchReviews(packageName: String): List<Review> = withContext(Dispatchers.IO) {
        val raw = prefs.getString(key(packageName), null) ?: return@withContext emptyList()
        try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i -> reviewFromJson(arr.getJSONObject(i)) }
                .sortedByDescending { it.createdAt }
        } catch (_: Exception) {
            emptyList()
        }
    }

    override suspend fun submitReview(review: Review): Boolean = withContext(Dispatchers.IO) {
        val existing = fetchReviews(review.packageName).filterNot { it.deviceId == review.deviceId }
        val updated = listOf(review) + existing
        val arr = JSONArray()
        updated.forEach { arr.put(reviewToJson(it)) }
        prefs.edit().putString(key(review.packageName), arr.toString()).apply()
        true
    }

    private fun key(pkg: String) = "reviews_$pkg"
}

/**
 * Supabase (PostgREST) backend. Uses plain OkHttp, no extra libraries needed.
 * Table schema: see REVIEWS_SETUP.md
 */
class SupabaseReviewBackend(
    private val baseUrl: String,
    private val anonKey: String,
    private val table: String,
    private val client: OkHttpClient
) : ReviewBackend {

    private val jsonType = "application/json; charset=utf-8".toMediaType()

    override suspend fun fetchReviews(packageName: String): List<Review> = withContext(Dispatchers.IO) {
        val pkg = URLEncoder.encode(packageName, "UTF-8")
        val url = "${baseUrl.trimEnd('/')}/rest/v1/$table" +
                "?package_name=eq.$pkg&order=created_at.desc&limit=100"
        val request = Request.Builder()
            .url(url)
            .header("apikey", anonKey)
            .header("Authorization", "Bearer $anonKey")
            .header("Accept", "application/json")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code}")
            val body = response.body?.string().orEmpty()
            val arr = JSONArray(body)
            (0 until arr.length()).map { i -> reviewFromSupabase(arr.getJSONObject(i)) }
        }
    }

    override suspend fun submitReview(review: Review): Boolean = withContext(Dispatchers.IO) {
        val url = "${baseUrl.trimEnd('/')}/rest/v1/$table?on_conflict=package_name,device_id"
        val payload = JSONObject().apply {
            put("package_name", review.packageName)
            put("device_id", review.deviceId)
            put("user_name", review.userName)
            put("rating", review.rating)
            put("comment", review.comment)
            put("app_version", review.appVersion)
        }
        val request = Request.Builder()
            .url(url)
            .header("apikey", anonKey)
            .header("Authorization", "Bearer $anonKey")
            .header("Prefer", "resolution=merge-duplicates,return=minimal")
            .post(payload.toString().toRequestBody(jsonType))
            .build()
        client.newCall(request).execute().use { it.isSuccessful }
    }

    private fun reviewFromSupabase(o: JSONObject): Review = Review(
        id = o.optString("id", UUID.randomUUID().toString()),
        packageName = o.optString("package_name"),
        userName = o.optString("user_name", "Nox user"),
        rating = o.optInt("rating", 5),
        comment = o.optString("comment", ""),
        createdAt = parseIsoMillis(o.optString("created_at", "")),
        deviceId = o.optString("device_id", ""),
        appVersion = o.optString("app_version", "")
    )

    private fun parseIsoMillis(value: String): Long = try {
        // e.g. 2026-11-30T10:00:00.123456+00:00
        val trimmed = value.substringBefore(".").substringBefore("+").removeSuffix("Z")
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US)
        fmt.timeZone = java.util.TimeZone.getTimeZone("UTC")
        fmt.parse(trimmed)?.time ?: System.currentTimeMillis()
    } catch (_: Exception) {
        System.currentTimeMillis()
    }
}

private fun reviewToJson(r: Review) = JSONObject().apply {
    put("id", r.id)
    put("packageName", r.packageName)
    put("userName", r.userName)
    put("rating", r.rating)
    put("comment", r.comment)
    put("createdAt", r.createdAt)
    put("deviceId", r.deviceId)
    put("appVersion", r.appVersion)
}

private fun reviewFromJson(o: JSONObject) = Review(
    id = o.optString("id"),
    packageName = o.optString("packageName"),
    userName = o.optString("userName", "Nox user"),
    rating = o.optInt("rating", 5),
    comment = o.optString("comment", ""),
    createdAt = o.optLong("createdAt", 0L),
    deviceId = o.optString("deviceId", ""),
    appVersion = o.optString("appVersion", "")
)

/**
 * Vercel backend (Option B: Vercel + GitHub JSON reviews.json).
 */
class VercelReviewBackend(
    private val baseUrl: String,
    private val client: OkHttpClient
) : ReviewBackend {

    private val jsonType = "application/json; charset=utf-8".toMediaType()

    override suspend fun fetchReviews(packageName: String): List<Review> = withContext(Dispatchers.IO) {
        val pkg = URLEncoder.encode(packageName, "UTF-8")
        val url = "${baseUrl.trimEnd('/')}/api/reviews?packageName=$pkg"
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code}")
            val body = response.body?.string().orEmpty()
            val arr = JSONObject(body).optJSONArray("reviews") ?: JSONArray()
            (0 until arr.length()).map { i -> reviewFromJson(arr.getJSONObject(i)) }
        }
    }

    override suspend fun submitReview(review: Review): Boolean = withContext(Dispatchers.IO) {
        val url = "${baseUrl.trimEnd('/')}/api/reviews"
        val payload = reviewToJson(review)
        val request = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonType))
            .build()
        client.newCall(request).execute().use { it.isSuccessful }
    }
}

/**
 * Ratings & reviews for each app. Uses Vercel backend when configured, then Supabase when
 * [ReviewConfig] is filled in, otherwise on-device storage. Falls back to local data on failure.
 */
class ReviewsRepository(context: Context) {

    private val prefs = context.getSharedPreferences("nox_store_user", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val local = LocalReviewBackend(context)
    private val vercelConfigured = StoreBackendConfig.isConfigured(context)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val backend: ReviewBackend = when {
        vercelConfigured -> VercelReviewBackend(
            baseUrl = StoreBackendConfig.getBaseUrl(context),
            client = httpClient
        )
        ReviewConfig.isOnline -> SupabaseReviewBackend(
            baseUrl = ReviewConfig.SUPABASE_URL,
            anonKey = ReviewConfig.SUPABASE_ANON_KEY,
            table = ReviewConfig.TABLE,
            client = httpClient
        )
        else -> local
    }

    val isOnline: Boolean get() = vercelConfigured || ReviewConfig.isOnline

    /** Anonymous, stable id so each phone has one review per app (editable). */
    val deviceId: String by lazy {
        prefs.getString(KEY_DEVICE_ID, null) ?: UUID.randomUUID().toString().also {
            prefs.edit().putString(KEY_DEVICE_ID, it).apply()
        }
    }

    var savedUserName: String
        get() = prefs.getString(KEY_USER_NAME, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_USER_NAME, value.trim()).apply()
        }

    private val _states = MutableStateFlow<Map<String, ReviewsState>>(emptyMap())
    val states: StateFlow<Map<String, ReviewsState>> = _states.asStateFlow()

    fun load(packageName: String) {
        updateState(packageName) { it.copy(isLoading = true, error = null) }
        scope.launch {
            val result = try {
                backend.fetchReviews(packageName)
            } catch (e: Exception) {
                Log.w(TAG, "Online reviews failed, using local: ${e.message}")
                updateState(packageName) { it.copy(error = "Couldn't load online reviews") }
                local.fetchReviews(packageName)
            }
            val mine = result.firstOrNull { it.deviceId == deviceId }
            updateState(packageName) {
                it.copy(
                    isLoading = false,
                    reviews = result,
                    summary = ReviewSummary.from(result),
                    myReview = mine
                )
            }
        }
    }

    fun submit(
        packageName: String,
        rating: Int,
        comment: String,
        userName: String,
        appVersion: String,
        onDone: (Boolean) -> Unit = {}
    ) {
        val name = userName.trim().ifBlank { "Nox user" }
        savedUserName = name
        val existing = _states.value[packageName]?.myReview
        val review = Review(
            id = existing?.id ?: UUID.randomUUID().toString(),
            packageName = packageName,
            userName = name,
            rating = rating.coerceIn(1, 5),
            comment = comment.trim().take(MAX_COMMENT),
            createdAt = System.currentTimeMillis(),
            deviceId = deviceId,
            appVersion = appVersion
        )
        updateState(packageName) { it.copy(isSubmitting = true) }
        scope.launch {
            val ok = try {
                backend.submitReview(review)
            } catch (e: Exception) {
                Log.w(TAG, "Submit review failed: ${e.message}")
                false
            }
            // Always keep a local copy so the user sees their own review
            try { local.submitReview(review) } catch (_: Exception) {}
            updateState(packageName) { it.copy(isSubmitting = false) }
            withContext(Dispatchers.Main) { onDone(ok) }
            load(packageName)
        }
    }

    private fun updateState(pkg: String, transform: (ReviewsState) -> ReviewsState) {
        _states.update { current ->
            current + (pkg to transform(current[pkg] ?: ReviewsState()))
        }
    }

    companion object {
        private const val TAG = "ReviewsRepository"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_USER_NAME = "review_user_name"
        const val MAX_COMMENT = 500
    }
}
