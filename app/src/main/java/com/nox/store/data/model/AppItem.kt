package com.nox.store.data.model

import android.os.Build
import java.text.DecimalFormat

data class AppItem(
    val id: String,
    val packageName: String,
    val name: String,
    val developer: String = "Nox Studios",
    val developerEmail: String = "",
    val developerWebsite: String = "",
    val developerLocation: String = "",
    val developerBio: String = "",
    val category: String = "Tools",
    val summary: String,
    val description: String,
    val iconUrl: String,
    val bannerUrl: String = "",
    val screenshots: List<String> = emptyList(),
    val latestVersionCode: Int,
    val latestVersionName: String,
    val installedVersionCode: Int? = null,
    val installedVersionName: String? = null,
    val downloadUrl: String,
    val sizeBytes: Long = 0L,
    val realStars: Int = 0,
    val realDownloads: Long = 0L,
    val githubRepo: String? = null,
    val changelog: List<String> = emptyList(),
    val minSdk: Int = 26,
    val targetSdk: Int = 35,
    val isFeatured: Boolean = false,
    val isSelfApp: Boolean = false,
    val isDevVerified: Boolean = false,
    val devBadgeLevel: String = "Starter",
    val releaseDate: String = "Recent",
    val releaseTrack: String = "production",
    val publishedAt: Long = 0L,
    /** Optional lowercase hex SHA-256 of the APK at [downloadUrl]; verified after download. */
    val sha256: String = "",
    /** Optional URL to a bundletool `.apks` split archive built by Nox Build Engine. */
    val splitsUrl: String = "",
    /** Optional lowercase hex SHA-256 of the `.apks` archive at [splitsUrl]. */
    val splitsSha256: String = "",
    /** Optional URL to `splits-manifest.json` for changed-split partial updates. */
    val splitsManifestUrl: String = "",
    /**
     * Real versionCode read from this release's APK (see ReleaseTracker).
     * When known it is the single source of truth for update detection.
     */
    val resolvedApkVersionCode: Long? = null
) {
    val isBeta: Boolean
        get() = releaseTrack.equals("beta", ignoreCase = true)

    val isAlpha: Boolean
        get() = releaseTrack.equals("alpha", ignoreCase = true)

    val isPreRelease: Boolean
        get() = isBeta || isAlpha

    val isNew: Boolean
        get() {
            if (publishedAt <= 0L) return false
            val fiveDaysMs = 5L * 24L * 60L * 60L * 1000L
            return (System.currentTimeMillis() - publishedAt) in 0L..fiveDaysMs
        }
    val isInstalled: Boolean
        get() = installedVersionCode != null

    /** True when this device's Android version can run the app. */
    val isCompatible: Boolean
        get() = Build.VERSION.SDK_INT >= minSdk

    val minAndroidLabel: String
        get() = androidVersionLabel(minSdk)

    val hasUpdate: Boolean
        get() {
            val installedCode = installedVersionCode ?: return false
            // 1. We already downloaded this exact release and know its real versionCode:
            //    only offer it if it is really newer than what's installed. This kills the
            //    "installed but downloads again and again" loop for Beta / mis-tagged releases.
            resolvedApkVersionCode?.let { return it > installedCode.toLong() }

            // 2. Catalog versionCode (only trusted when it is clearly newer)
            if (latestVersionCode > installedCode) return true

            // 3. Fall back to comparing version names, ignoring "-beta2", "-rc1" suffixes
            val installedName = installedVersionName ?: return false
            return isNewerVersionName(latestVersionName, installedName)
        }

    private fun numericCore(name: String): List<Int> {
        val core = Regex("""\d+(\.\d+)*""").find(name.trim().removePrefix("v").removePrefix("V"))?.value
            ?: return emptyList()
        return core.split(".").mapNotNull { it.toIntOrNull() }
    }

    private fun isNewerVersionName(remote: String, installed: String): Boolean {
        val rParts = numericCore(remote)
        val iParts = numericCore(installed)
        if (rParts.isEmpty() || iParts.isEmpty()) return false
        val maxLen = maxOf(rParts.size, iParts.size)
        for (idx in 0 until maxLen) {
            val r = rParts.getOrElse(idx) { 0 }
            val i = iParts.getOrElse(idx) { 0 }
            if (r > i) return true
            if (r < i) return false
        }
        return false
    }

    val formattedSize: String
        get() {
            if (sizeBytes <= 0) return "-- MB"
            val mb = sizeBytes / (1024.0 * 1024.0)
            return if (mb < 1.0) {
                "${sizeBytes / 1024} KB"
            } else {
                "${DecimalFormat("#.#").format(mb)} MB"
            }
        }

    val formattedDownloads: String
        get() {
            return when {
                realDownloads <= 0 -> "New"
                realDownloads < 1000 -> "$realDownloads"
                realDownloads < 1_000_000 -> "${DecimalFormat("#.#").format(realDownloads / 1000.0)}K"
                else -> "${DecimalFormat("#.#").format(realDownloads / 1_000_000.0)}M"
            }
        }

    val formattedRating: String
        get() {
            return if (realStars > 0) "$realStars" else "New"
        }

    companion object {
        fun androidVersionLabel(api: Int): String = when {
            api >= 36 -> "Android 16"
            api == 35 -> "Android 15"
            api == 34 -> "Android 14"
            api == 33 -> "Android 13"
            api == 32 -> "Android 12L"
            api == 31 -> "Android 12"
            api == 30 -> "Android 11"
            api == 29 -> "Android 10"
            api == 28 -> "Android 9"
            api == 27 -> "Android 8.1"
            api == 26 -> "Android 8.0"
            api == 25 -> "Android 7.1"
            api == 24 -> "Android 7.0"
            api == 23 -> "Android 6.0"
            api == 22 -> "Android 5.1"
            else -> "Android 5.0"
        }
    }
}
