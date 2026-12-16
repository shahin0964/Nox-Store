package com.nox.store.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.nox.store.R
import com.nox.store.data.model.AppItem
import com.nox.store.data.model.AppReleaseHistoryItem
import com.nox.store.data.model.DownloadState
import com.nox.store.data.repository.StoreBackendConfig
import com.nox.store.NoxStoreApp
import com.nox.store.ui.components.AppIcon
import com.nox.store.ui.components.ReviewsSection
import com.nox.store.ui.theme.NoxAccentPink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

@Composable
fun AppDetailScreen(
    app: AppItem,
    downloadState: DownloadState,
    onBackClick: () -> Unit,
    onActionClick: () -> Unit,
    onCancelDownload: () -> Unit,
    modifier: Modifier = Modifier,
    isWishlisted: Boolean = false,
    onToggleWishlist: () -> Unit = {}
) {
    val context = LocalContext.current
    val colorScheme = MaterialTheme.colorScheme
    val coroutineScope = rememberCoroutineScope()
    var selectedScreenshotUrl by remember { mutableStateOf<String?>(null) }
    var supportExpanded by remember { mutableStateOf(true) }
    var readmeAboutText by remember(app.packageName, app.githubRepo) { mutableStateOf<String?>(null) }
    var aboutExpanded by remember(app.packageName) { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var selectedReportReason by remember { mutableStateOf("Broken download link") }
    var reportDetails by remember { mutableStateOf("") }
    var isSubmittingReport by remember { mutableStateOf(false) }
    var versionHistoryExpanded by remember(app.packageName) { mutableStateOf(false) }
    var releaseHistory by remember(app.packageName) { mutableStateOf<List<AppReleaseHistoryItem>>(emptyList()) }
    var isLoadingReleases by remember(app.packageName) { mutableStateOf(false) }
    var releaseHistoryError by remember(app.packageName) { mutableStateOf<String?>(null) }

    LaunchedEffect(versionHistoryExpanded, app.githubRepo) {
        val repo = app.githubRepo?.trim().orEmpty()
        if (versionHistoryExpanded && repo.isNotBlank() && releaseHistory.isEmpty() && !isLoadingReleases) {
            isLoadingReleases = true
            releaseHistoryError = null
            val baseUrl = StoreBackendConfig.getBaseUrl(context)
            val result = fetchReleaseHistory(baseUrl, repo)
            result.onSuccess { list ->
                releaseHistory = list
                if (list.isEmpty()) {
                    releaseHistoryError = "No older releases found."
                }
            }.onFailure { err ->
                releaseHistoryError = err.message ?: "Failed to load version history"
            }
            isLoadingReleases = false
        }
    }

    LaunchedEffect(app.githubRepo) {
        val repo = app.githubRepo?.trim().orEmpty()
        if (repo.isNotBlank()) {
            readmeAboutText = fetchFormattedReadme(repo)
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colorScheme.background),
        contentPadding = PaddingValues(bottom = 60.dp)
    ) {
        // Top App Bar
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBackClick) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = colorScheme.onSurface
                    )
                }

                Row {
                IconButton(onClick = onToggleWishlist) {
                    Icon(
                        imageVector = if (isWishlisted) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = if (isWishlisted) "Remove from wishlist" else "Add to wishlist",
                        tint = if (isWishlisted) NoxAccentPink else colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(
                                Intent.EXTRA_TEXT,
                                "Check out ${app.name} on Nox Store: https://nox-store-api.vercel.app/app/${app.packageName}"
                            )
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share App"))
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Share",
                        tint = colorScheme.onSurface
                    )
                }
                IconButton(onClick = { showReportDialog = true }) {
                    Icon(
                        imageVector = Icons.Rounded.Flag,
                        contentDescription = "Report App",
                        tint = colorScheme.onSurfaceVariant
                    )
                }
                }
            }
        }

        // Feature graphic (Play Store style) when the catalog provides a banner
        if (app.bannerUrl.isNotBlank()) {
            item {
                AsyncImage(
                    model = app.bannerUrl,
                    contentDescription = "${app.name} banner",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .height(180.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(colorScheme.surfaceContainerHigh)
                )
            }
        }

        // Header: Icon, Title, Developer, Category
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppIcon(
                    iconUrl = app.iconUrl,
                    appName = app.name,
                    sizeDp = 88,
                    packageName = app.packageName
                )

                Spacer(modifier = Modifier.width(18.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = app.name,
                            modifier = Modifier.weight(1f, fill = false),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = colorScheme.onSurface
                            )
                        )
                        if (app.isBeta || app.isAlpha) {
                            Spacer(modifier = Modifier.width(8.dp))
                            val badgeColor = if (app.isAlpha) Color(0xFFEF4444) else Color(0xFFF59E0B)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(badgeColor.copy(alpha = 0.2f))
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = if (app.isAlpha) "ALPHA" else "BETA",
                                    color = badgeColor,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = app.developer,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.primary
                        )
                        if (app.isDevVerified || app.isSelfApp) {
                            Icon(
                                imageVector = Icons.Rounded.Verified,
                                contentDescription = "Verified Developer",
                                tint = if (app.isSelfApp) Color(0xFFFFB300) else colorScheme.secondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        if (app.isSelfApp) Color(0xFFFFB300).copy(alpha = 0.2f)
                                        else colorScheme.secondary.copy(alpha = 0.15f)
                                    )
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = if (app.isSelfApp) "Store Founder" else app.devBadgeLevel,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (app.isSelfApp) Color(0xFFFFB300) else colorScheme.secondary
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(colorScheme.surfaceVariant)
                                .border(1.dp, colorScheme.outlineVariant, RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = app.category,
                                fontSize = 11.sp,
                                color = colorScheme.onSurfaceVariant
                            )
                        }

                        if (app.isSelfApp) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(colorScheme.primary.copy(alpha = 0.2f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "SELF-UPDATE ACTIVE",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colorScheme.secondary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Real Stats Pillars: Stars, Download Size, Real Downloads
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = app.formattedRating,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = null,
                            tint = if (app.realStars > 0) Color(0xFFFFB300) else colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = if (app.realStars > 0) "${app.realStars} GitHub Stars" else "Community App",
                        fontSize = 11.sp,
                        color = colorScheme.onSurfaceVariant
                    )
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(28.dp)
                        .background(colorScheme.outline)
                )

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = app.formattedSize,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = colorScheme.onSurface
                    )
                    Text(
                        text = "Download Size",
                        fontSize = 11.sp,
                        color = colorScheme.onSurfaceVariant
                    )
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(28.dp)
                        .background(colorScheme.outline)
                )

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = app.formattedDownloads,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = colorScheme.onSurface
                    )
                    Text(
                        text = "Total Downloads",
                        fontSize = 11.sp,
                        color = colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Primary Action / Download Progress Section
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp)
            ) {
                when (downloadState) {
                    is DownloadState.Downloading -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(colorScheme.surfaceVariant)
                                .border(1.dp, colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                                .padding(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Downloading ${downloadState.progressPercent}%",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    color = colorScheme.onSurface
                                )

                                IconButton(
                                    onClick = onCancelDownload,
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Cancel",
                                        tint = colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            LinearProgressIndicator(
                                progress = { downloadState.progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = colorScheme.primary,
                                trackColor = colorScheme.primary.copy(alpha = 0.15f)
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = downloadState.formattedProgress,
                                    fontSize = 11.sp,
                                    color = colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = downloadState.formattedSpeed,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colorScheme.secondary
                                )
                            }
                        }
                    }

                    is DownloadState.Connecting -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .clip(RoundedCornerShape(25.dp))
                                .background(colorScheme.primary.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = colorScheme.primary,
                                    strokeWidth = 2.dp
                                )
                                Text(
                                    text = "Connecting to CDN...",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colorScheme.primary
                                )
                            }
                        }
                    }

                    is DownloadState.Installing -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .clip(RoundedCornerShape(25.dp))
                                .background(colorScheme.primary.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Installing package in background...",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = colorScheme.primary
                            )
                        }
                    }

                    else -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (downloadState is DownloadState.Failed) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(colorScheme.error.copy(alpha = 0.14f))
                                        .border(1.dp, colorScheme.error.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = downloadState.error,
                                        color = colorScheme.error,
                                        fontSize = 12.sp
                                    )
                                }
                            }

                            val btnText = when {
                                app.isSelfApp && app.hasUpdate -> "Update Nox Store to v${app.latestVersionName}"
                                app.hasUpdate -> "Update to v${app.latestVersionName}"
                                app.isInstalled -> stringResource(R.string.action_open)
                                downloadState is DownloadState.Downloaded -> stringResource(R.string.action_install)
                                else -> stringResource(R.string.action_install)
                            }
                            val isTonal = app.isInstalled && !app.hasUpdate && app.isSelfApp
                            val btnColor = if (isTonal) colorScheme.primary.copy(alpha = 0.14f) else colorScheme.primary
                            val btnTextColor = if (isTonal) colorScheme.primary else colorScheme.onPrimary

                            val canUninstall = app.isInstalled && !app.isSelfApp
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                            if (canUninstall) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(24.dp))
                                        .border(1.dp, colorScheme.outlineVariant, RoundedCornerShape(24.dp))
                                        .clickable {
                                            try {
                                                val intent = Intent(
                                                    Intent.ACTION_DELETE,
                                                    Uri.parse("package:${app.packageName}")
                                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                context.startActivity(intent)
                                            } catch (_: Exception) {
                                                // Fallback: open the system app info page
                                                val info = Intent(
                                                    android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                    Uri.parse("package:${app.packageName}")
                                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                context.startActivity(info)
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = stringResource(R.string.action_uninstall),
                                        color = colorScheme.primary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(btnColor)
                                    .clickable { onActionClick() },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = btnText,
                                    color = btnTextColor,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            }
                        }
                    }
                }
            }
        }

        // Play Store Style Screenshots Gallery
        if (app.screenshots.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = "Screenshots",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onSurface
                    ),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                )

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(app.screenshots) { url ->
                        Box(
                            modifier = Modifier
                                .width(175.dp)
                                .height(310.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(colorScheme.surfaceVariant)
                                .border(1.dp, colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                                .clickable { selectedScreenshotUrl = url }
                        ) {
                            AsyncImage(
                                model = url,
                                contentDescription = "Screenshot",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        }
                    }
                }
            }
        }

        // Ratings & reviews (on-device now, Supabase when configured in ReviewConfig)
        item {
            Spacer(modifier = Modifier.height(8.dp))
            ReviewsSection(app = app, repository = NoxStoreApp.instance.reviewsRepository)
        }

        // What's New / Changelog
        if (app.changelog.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(20.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(colorScheme.surfaceVariant)
                        .border(1.dp, colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "What's new",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = colorScheme.onSurface
                            )
                        )
                        Text(
                            text = "v${app.latestVersionName}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.secondary
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    app.changelog.forEach { logItem ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = "• ",
                                color = colorScheme.secondary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = logItem,
                                fontSize = 13.sp,
                                color = colorScheme.onSurface,
                                lineHeight = 18.sp
                            )
                        }
                    }
                }
            }
        }

        // About this app
        item {
            Spacer(modifier = Modifier.height(20.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
            ) {
                Text(
                    text = "About this app",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onSurface
                    )
                )

                Spacer(modifier = Modifier.height(8.dp))

                val aboutContent = readmeAboutText?.takeIf { it.isNotBlank() }
                    ?: app.description.ifBlank { app.summary }

                Text(
                    text = aboutContent,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = colorScheme.onSurfaceVariant,
                        lineHeight = 21.sp
                    ),
                    maxLines = if (aboutExpanded) Int.MAX_VALUE else 7,
                    overflow = TextOverflow.Ellipsis
                )

                if (aboutContent.length > 220 || aboutContent.lines().size > 7) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (aboutExpanded) "Show less" else "Read more",
                        color = colorScheme.primary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { aboutExpanded = !aboutExpanded }
                            .padding(vertical = 4.dp)
                    )
                }
            }
        }

        // Play Store Style App Support / Developer Contact Section
        item {
            val effectiveWebsite = app.developerWebsite.trim()
            val hasSupportInfo = app.developerEmail.isNotBlank() ||
                effectiveWebsite.isNotBlank() ||
                app.developerLocation.isNotBlank() ||
                app.developerBio.isNotBlank()

            if (hasSupportInfo) {
                Spacer(modifier = Modifier.height(20.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(colorScheme.surfaceVariant)
                        .border(1.dp, colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { supportExpanded = !supportExpanded },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "App support & Developer",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = colorScheme.onSurface
                                )
                            )
                            Text(
                                text = app.developer,
                                fontSize = 11.sp,
                                color = colorScheme.secondary
                            )
                        }
                        Icon(
                            imageVector = if (supportExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = colorScheme.onSurfaceVariant
                        )
                    }

                    AnimatedVisibility(visible = supportExpanded) {
                        Column(
                            modifier = Modifier.padding(top = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (app.developerBio.isNotBlank()) {
                                Text(
                                    text = app.developerBio,
                                    fontSize = 12.sp,
                                    color = colorScheme.onSurfaceVariant,
                                    lineHeight = 17.sp
                                )
                            }

                            if (effectiveWebsite.isNotBlank()) {
                                DeveloperSupportRow(
                                    icon = Icons.Rounded.Language,
                                    label = "Website",
                                    value = effectiveWebsite,
                                    onClick = {
                                        val url = if (effectiveWebsite.startsWith("http")) effectiveWebsite else "https://$effectiveWebsite"
                                        try {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                        } catch (_: Exception) {}
                                    }
                                )
                            }

                            if (app.developerEmail.isNotBlank()) {
                                DeveloperSupportRow(
                                    icon = Icons.Rounded.Email,
                                    label = "Support email",
                                    value = app.developerEmail,
                                    onClick = {
                                        try {
                                            val mailIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${app.developerEmail}"))
                                            context.startActivity(mailIntent)
                                        } catch (_: Exception) {}
                                    }
                                )
                            }

                            if (app.developerLocation.isNotBlank()) {
                                DeveloperSupportRow(
                                    icon = Icons.Rounded.LocationOn,
                                    label = "Address",
                                    value = app.developerLocation,
                                    onClick = null
                                )
                            }
                        }
                    }
                }
            }
        }

        // App Specifications & Technical Details
        item {
            Spacer(modifier = Modifier.height(20.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(colorScheme.surfaceVariant)
                    .border(1.dp, colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                    .padding(16.dp)
            ) {
                Text(
                    text = "App Specifications",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onSurface
                    )
                )

                Spacer(modifier = Modifier.height(12.dp))

                SpecRow(label = "Package Name", value = app.packageName)
                SpecRow(label = "Version Name", value = app.latestVersionName)
                SpecRow(
                    label = "Version Code",
                    value = app.resolvedApkVersionCode?.toString() ?: "${app.latestVersionCode}"
                )
                SpecRow(
                    label = "Installed Version",
                    value = if (app.isInstalled) "v${app.installedVersionName} (${app.installedVersionCode})" else "Not Installed"
                )
                SpecRow(label = "Minimum Android", value = "${app.minAndroidLabel} (API ${app.minSdk})")
                SpecRow(label = "Target Android", value = "${AppItem.androidVersionLabel(app.targetSdk)} (API ${app.targetSdk})")
                SpecRow(
                    label = "This device",
                    value = if (app.isCompatible) {
                        "Compatible • ${AppItem.androidVersionLabel(android.os.Build.VERSION.SDK_INT)}"
                    } else {
                        "Not compatible • needs ${app.minAndroidLabel}"
                    }
                )
                SpecRow(
                    label = "Auto Updates",
                    value = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                        "Silent, in background"
                    } else {
                        "Downloaded in background, tap to install"
                    }
                )
                if (com.nox.store.NoxStoreApp.instance.settingsRepository.settings.value.developerMode) {
                    SpecRow(label = "Release track", value = app.releaseTrack)
                    SpecRow(
                        label = "Real APK code",
                        value = app.resolvedApkVersionCode?.toString() ?: "Verified after first download"
                    )
                    SpecRow(label = "Update available", value = if (app.hasUpdate) "Yes" else "No")
                    SpecRow(label = "Download URL", value = app.downloadUrl)
                    if (app.sha256.isNotBlank()) SpecRow(label = "SHA-256", value = app.sha256)
                }
                if (app.githubRepo != null) {
                    SpecRow(label = "Source Repository", value = app.githubRepo)
                }
            }
        }

        // Older Versions / Release History
        if (!app.githubRepo.isNullOrBlank()) {
            item {
                Spacer(modifier = Modifier.height(16.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(colorScheme.surfaceVariant)
                        .border(1.dp, colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { versionHistoryExpanded = !versionHistoryExpanded },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Version History",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = colorScheme.onSurface
                                )
                            )
                        }
                        Icon(
                            imageVector = if (versionHistoryExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = colorScheme.onSurfaceVariant
                        )
                    }

                    AnimatedVisibility(visible = versionHistoryExpanded) {
                        Column(modifier = Modifier.padding(top = 12.dp)) {
                            if (isLoadingReleases) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                                }
                            } else if (releaseHistoryError != null) {
                                Text(
                                    text = releaseHistoryError ?: "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colorScheme.onSurfaceVariant
                                )
                            } else {
                                releaseHistory.forEach { rel ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = rel.tagName.ifBlank { rel.name },
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = colorScheme.onSurface
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val metaParts = buildList {
                                                if (rel.publishedAt.length >= 10) add(rel.publishedAt.take(10))
                                                if (rel.sizeBytes > 0L) {
                                                    val mb = rel.sizeBytes / (1024.0 * 1024.0)
                                                    add(String.format("%.1f MB", mb))
                                                }
                                            }
                                            if (metaParts.isNotEmpty()) {
                                                Text(
                                                    text = metaParts.joinToString(" • "),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        TextButton(
                                            onClick = {
                                                NoxStoreApp.instance.downloadManager.startDownload(
                                                    app.copy(
                                                        latestVersionName = rel.tagName.ifBlank { app.latestVersionName },
                                                        downloadUrl = rel.downloadUrl,
                                                        sizeBytes = rel.sizeBytes,
                                                        sha256 = ""
                                                    ),
                                                    autoInstall = true,
                                                    unattended = true
                                                )
                                                Toast.makeText(
                                                    context,
                                                    "Downloading ${rel.tagName.ifBlank { rel.name }}...",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Download,
                                                contentDescription = "Download",
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Download")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Full-screen Screenshot Viewer Dialog
    if (selectedScreenshotUrl != null) {
        Dialog(
            onDismissRequest = { selectedScreenshotUrl = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.94f))
                    .clickable { selectedScreenshotUrl = null },
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = selectedScreenshotUrl,
                    contentDescription = "Screenshot Preview",
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    contentScale = ContentScale.Fit
                )

                IconButton(
                    onClick = { selectedScreenshotUrl = null },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.6f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = Color.White
                    )
                }
            }
        }
    }

    if (showReportDialog) {
        val reportReasons = listOf(
            "Broken download link",
            "App crashes / bug",
            "Spam or misleading",
            "Other"
        )
        AlertDialog(
            onDismissRequest = { if (!isSubmittingReport) showReportDialog = false },
            title = { Text("Report ${app.name}") },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    reportReasons.forEach { reason ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !isSubmittingReport) {
                                    selectedReportReason = reason
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedReportReason == reason,
                                onClick = { if (!isSubmittingReport) selectedReportReason = reason }
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = reason, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = reportDetails,
                        onValueChange = { reportDetails = it },
                        label = { Text("Additional details (optional)") },
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 3,
                        enabled = !isSubmittingReport
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isSubmittingReport,
                    onClick = {
                        isSubmittingReport = true
                        coroutineScope.launch {
                            val baseUrl = StoreBackendConfig.getBaseUrl(context)
                            val result = submitAppReport(
                                baseUrl = baseUrl,
                                packageName = app.packageName,
                                appName = app.name,
                                reason = selectedReportReason,
                                details = reportDetails.trim()
                            )
                            isSubmittingReport = false
                            result.onSuccess {
                                Toast.makeText(context, "Report submitted. Thank you!", Toast.LENGTH_SHORT).show()
                                reportDetails = ""
                                showReportDialog = false
                            }.onFailure { err ->
                                Toast.makeText(
                                    context,
                                    err.message ?: "Failed to submit report",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                ) {
                    Text(if (isSubmittingReport) "Sending..." else "Submit")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isSubmittingReport,
                    onClick = { showReportDialog = false }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

private suspend fun fetchReleaseHistory(
    baseUrl: String,
    repo: String
): Result<List<AppReleaseHistoryItem>> = withContext(Dispatchers.IO) {
    runCatching {
        val url = URL("${baseUrl.trimEnd('/')}/api/releases?repo=${URLEncoder.encode(repo, "UTF-8")}")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 10_000
        }
        val code = conn.responseCode
        val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader()?.readText().orEmpty()
        if (code !in 200..299) {
            error("HTTP $code: $body")
        }
        val json = JSONObject(body)
        val arr = json.optJSONArray("releases") ?: return@runCatching emptyList()
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val downloadUrl = obj.optString("downloadUrl")
                if (downloadUrl.isBlank()) continue
                add(
                    AppReleaseHistoryItem(
                        tagName = obj.optString("tagName"),
                        name = obj.optString("name"),
                        publishedAt = obj.optString("publishedAt"),
                        downloadUrl = downloadUrl,
                        sizeBytes = obj.optLong("sizeBytes", 0L)
                    )
                )
            }
        }
    }
}

private suspend fun submitAppReport(
    baseUrl: String,
    packageName: String,
    appName: String,
    reason: String,
    details: String
): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
        val url = URL("${baseUrl.trimEnd('/')}/api/report")
        val payload = JSONObject().apply {
            put("packageName", packageName)
            put("appName", appName)
            put("reason", reason)
            put("details", details)
        }
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json")
            doOutput = true
            connectTimeout = 10_000
            readTimeout = 10_000
        }
        conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader()?.readText().orEmpty()
        if (code !in 200..299) {
            error("HTTP $code: $body")
        }
    }
}

@Composable
private fun DeveloperSupportRow(
    icon: ImageVector,
    label: String,
    value: String,
    onClick: (() -> Unit)?
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = colorScheme.secondary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Text(
                text = label,
                fontSize = 11.sp,
                color = colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun SpecRow(label: String, value: String) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = colorScheme.onSurface
        )
    }
}

private suspend fun fetchFormattedReadme(repoFullName: String): String? = withContext(Dispatchers.IO) {
    val branches = listOf("main", "master")
    for (branch in branches) {
        try {
            val url = URL("https://raw.githubusercontent.com/$repoFullName/$branch/README.md")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("User-Agent", "NoxStore/1.0.0")
            }
            if (conn.responseCode == 200) {
                val raw = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                val formatted = formatReadmeForStore(raw)
                if (formatted.isNotBlank()) return@withContext formatted
            }
            conn.disconnect()
        } catch (_: Exception) {
        }
    }
    null
}

private fun formatReadmeForStore(raw: String): String {
    val lines = raw
        .replace(Regex("<[^>]+>"), "")
        .replace(Regex("\\[!\\[[^\\]]*\\]\\([^)]*\\)\\]\\([^)]*\\)"), "")
        .replace(Regex("!\\[[^\\]]*\\]\\([^)]*\\)"), "")
        .replace(Regex("\\[([^\\]]+)\\]\\([^)]+\\)"), "$1")
        .replace(Regex("```[a-zA-Z0-9_-]*"), "")
        .replace("```", "")
        .replace("**", "")
        .replace("`", "")
        .lines()

    val cleaned = mutableListOf<String>()
    var blankRun = 0
    for (line in lines) {
        val t = line.trim()
        if (t.matches(Regex("^[-*_]{3,}$"))) continue
        if (t.startsWith("|") && t.endsWith("|")) {
            if (t.contains("---")) continue
            val cells = t.trim('|').split('|').map { it.trim() }.filter { it.isNotBlank() }
            if (cells.isNotEmpty()) {
                cleaned.add("• ${cells.joinToString(" — ")}")
                blankRun = 0
            }
            continue
        }
        if (t.isBlank()) {
            if (cleaned.isNotEmpty() && blankRun == 0) {
                cleaned.add("")
                blankRun = 1
            }
            continue
        }
        blankRun = 0
        val normalized = when {
            t.startsWith("#") -> t.trimStart('#').trim()
            t.startsWith("- ") || t.startsWith("* ") -> "• ${t.drop(2).trim()}"
            else -> t
        }
        if (normalized.isNotBlank()) cleaned.add(normalized)
    }

    return cleaned.joinToString("\n").trim().take(3500)
}
