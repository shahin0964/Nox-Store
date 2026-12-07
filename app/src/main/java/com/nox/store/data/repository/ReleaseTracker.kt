package com.nox.store.data.repository

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.nox.store.data.model.AppItem
import org.json.JSONObject
import java.io.File

/**
 * Remembers the REAL versionCode inside each released APK.
 *
 * Why: the catalog / GitHub tag ("v1.0.12") does not tell us the APK's actual versionCode.
 * The old code turned the last tag number into a versionCode (12), while the APK might be
 * versionCode 1. After installing, the store still saw "1 < 12 = update available" and the
 * auto-updater downloaded + reinstalled the same APK forever (the Beta re-download loop).
 *
 * Now, once an APK for a release has been downloaded, we read its manifest and store
 * releaseKey -> (versionCode, versionName, minSdk). Update detection then compares the
 * installed versionCode with the real one, so a finished install is never offered again.
 *
 * It also counts failed install attempts per release so background auto-update
 * backs off instead of retrying a broken release every few hours.
 */
object ReleaseTracker {
    private const val TAG = "ReleaseTracker"
    private const val PREFS = "nox_release_tracker"
    private const val MAX_AUTO_ATTEMPTS = 3

    data class ApkMeta(
        val versionCode: Long,
        val versionName: String,
        val minSdk: Int,
        val packageName: String
    )

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** One key per published release: a new tag/asset/name gives a new key. */
    fun releaseKey(app: AppItem): String =
        "${app.packageName}|${app.downloadUrl}|${app.latestVersionName}"

    /** Read versionCode / versionName / minSdk straight from the APK file. */
    fun readApkMeta(context: Context, apk: File): ApkMeta? {
        return try {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(apk.absolutePath, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(apk.absolutePath, 0)
            } ?: return null
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
            val minSdk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                info.applicationInfo?.minSdkVersion ?: 1
            } else {
                1
            }
            ApkMeta(code, info.versionName ?: "", minSdk, info.packageName ?: "")
        } catch (e: Exception) {
            Log.w(TAG, "Could not read APK meta from ${apk.name}", e)
            null
        }
    }

    fun remember(context: Context, app: AppItem, meta: ApkMeta) {
        val obj = JSONObject()
            .put("code", meta.versionCode)
            .put("name", meta.versionName)
            .put("minSdk", meta.minSdk)
            .put("pkg", meta.packageName)
        prefs(context).edit().putString("meta:" + releaseKey(app), obj.toString()).apply()
        Log.i(TAG, "Release ${app.packageName} ${app.latestVersionName} -> real versionCode ${meta.versionCode}")
    }

    fun knownMeta(context: Context, app: AppItem): ApkMeta? {
        val raw = prefs(context).getString("meta:" + releaseKey(app), null) ?: return null
        return try {
            val o = JSONObject(raw)
            ApkMeta(o.getLong("code"), o.optString("name"), o.optInt("minSdk", 1), o.optString("pkg"))
        } catch (_: Exception) {
            null
        }
    }

    /** Attach the real APK versionCode (if we know it) so [AppItem.hasUpdate] can trust it. */
    fun annotate(context: Context, app: AppItem): AppItem {
        val meta = knownMeta(context, app) ?: return app.copy(resolvedApkVersionCode = null)
        return app.copy(
            resolvedApkVersionCode = meta.versionCode,
            minSdk = if (meta.minSdk > 1) meta.minSdk else app.minSdk
        )
    }

    // ---- Auto-update back-off -------------------------------------------------------------

    fun recordFailure(context: Context, app: AppItem) {
        val key = "fail:" + releaseKey(app)
        val p = prefs(context)
        p.edit().putInt(key, p.getInt(key, 0) + 1).apply()
    }

    fun clearFailures(context: Context, app: AppItem) {
        prefs(context).edit().remove("fail:" + releaseKey(app)).apply()
    }

    fun failureCount(context: Context, app: AppItem): Int =
        prefs(context).getInt("fail:" + releaseKey(app), 0)

    fun shouldAutoUpdate(context: Context, app: AppItem): Boolean =
        failureCount(context, app) < MAX_AUTO_ATTEMPTS

    /** Developer option: forget everything (forces fresh detection). */
    fun reset(context: Context) {
        prefs(context).edit().clear().apply()
    }

    fun entryCount(context: Context): Int =
        prefs(context).all.keys.count { it.startsWith("meta:") }
}
