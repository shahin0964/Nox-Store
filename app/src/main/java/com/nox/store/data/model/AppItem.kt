package com.nox.store.data.model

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
    val sha256: String = ""
) {
    val isBeta: Boolean
        get() = releaseTrack.equals("beta", ignoreCase = true)

    val isNew: Boolean
        get() {
            if (publishedAt <= 0L) return false
            val fiveDaysMs = 5L * 24L * 60L * 60L * 1000L
            return (System.currentTimeMillis() - publishedAt) in 0L..fiveDaysMs
        }
    val isInstalled: Boolean
        get() = installedVersionCode != null

    val hasUpdate: Boolean
        get() {
            val installedCode = installedVersionCode ?: return false
            if (latestVersionCode > installedCode) return true
            val installedName = installedVersionName ?: return false
            return isNewerVersionName(latestVersionName, installedName)
        }

    private fun isNewerVersionName(remote: String, installed: String): Boolean {
        val rParts = remote.trim().removePrefix("v").split(Regex("[^0-9]+")).filter { it.isNotEmpty() }.mapNotNull { it.toIntOrNull() }
        val iParts = installed.trim().removePrefix("v").split(Regex("[^0-9]+")).filter { it.isNotEmpty() }.mapNotNull { it.toIntOrNull() }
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
}
