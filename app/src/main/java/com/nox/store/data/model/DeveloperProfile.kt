package com.nox.store.data.model

data class DeveloperProfile(
    val username: String,
    val displayName: String = "",
    val studioName: String = "",
    val email: String = "",
    val website: String = "",
    val location: String = "",
    val avatarUrl: String = "",
    val bio: String = "",
    val publicRepos: Int = 0,
    val token: String? = null,
    val isVerified: Boolean = false,
    val badgeLevel: String = "Starter",
    val isOwner: Boolean = false,
    val isBanned: Boolean = false,
    val isTrusted: Boolean = false
)

data class RegisteredDeveloper(
    val username: String,
    val displayName: String = "",
    val studioName: String = "",
    val avatarUrl: String = "",
    val email: String = "",
    val website: String = "",
    val location: String = "",
    val bio: String = "",
    val publicRepos: Int = 0,
    val isVerified: Boolean = false,
    val badgeLevel: String = "Starter",
    val isBanned: Boolean = false,
    val isTrusted: Boolean = false,
    val joinedAt: Long = 0L,
    val lastActiveAt: Long = 0L
)

data class SubmissionStatusItem(
    val packageName: String,
    val name: String,
    val latestVersionName: String,
    val status: String, // "pending" or "approved"
    val submittedAt: Long = 0L
)

data class AppReportItem(
    val id: String,
    val packageName: String,
    val appName: String,
    val reason: String,
    val details: String = "",
    val createdAt: Long = 0L
)

data class AppReleaseHistoryItem(
    val tagName: String,
    val name: String,
    val publishedAt: String,
    val downloadUrl: String,
    val sizeBytes: Long = 0L
)

data class OwnerRepoItem(
    val fullName: String,
    val name: String,
    val description: String = "",
    val pushedAt: String = "",
    val isPrivate: Boolean = false,
    val isPublished: Boolean = false,
    val publishedAppName: String = "",
    val publishedVersion: String = "",
    val releaseTag: String = "",
    val hasAab: Boolean = false,
    val aabName: String = "",
    val aabUrl: String = "",
    val aabAssetId: Long = 0L,
    val hasNewUpdate: Boolean = false
)

data class GitHubRepoItem(
    val name: String,
    val fullName: String,
    val description: String = "",
    val stars: Int = 0,
    val defaultBranch: String = "main",
    val updatedAt: String = ""
)

data class RepoAppPreview(
    val repoFullName: String,
    val appName: String,
    val packageName: String,
    val summary: String,
    val category: String = "Tools",
    val latestTag: String,
    val apkUrl: String,
    val apkSize: Long,
    val hasValidApk: Boolean,
    val screenshots: List<String> = emptyList(),
    val errorMessage: String? = null
)

data class StoreNotice(
    val title: String = "STORE ANNOUNCEMENT",
    val message: String = "",
    val type: String = "INFO" // "INFO", "UPDATE", "WARNING"
)

data class DeveloperBadgeData(
    val username: String,
    val isVerified: Boolean = false,
    val level: String = "Starter" // "Starter", "Pro Dev", "Elite Dev", "Store Founder"
)

data class DeviceCodeResponse(
    val deviceCode: String,
    val userCode: String,
    val verificationUri: String = "https://github.com/login/device",
    val expiresIn: Int = 900,
    val interval: Int = 5
)
