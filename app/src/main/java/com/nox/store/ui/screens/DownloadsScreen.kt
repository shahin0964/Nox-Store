package com.nox.store.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nox.store.R
import com.nox.store.data.model.AppItem
import com.nox.store.data.model.DownloadState
import com.nox.store.ui.components.AppIcon
import com.nox.store.ui.components.PillButton
import com.nox.store.ui.components.ScreenHeader
import com.nox.store.ui.components.SectionHeader
import com.nox.store.ui.theme.NoxInstallGreen

private data class DownloadEntry(val pkg: String, val app: AppItem?, val state: DownloadState)

@Composable
fun DownloadsScreen(
    apps: List<AppItem>,
    downloadStates: Map<String, DownloadState>,
    onCancelDownload: (String) -> Unit,
    onRetryDownload: (AppItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val entries = downloadStates
        .filter { (_, state) -> state !is DownloadState.Idle }
        .map { (pkg, state) -> DownloadEntry(pkg, apps.firstOrNull { it.packageName == pkg }, state) }

    val inProgress = entries.filter {
        it.state is DownloadState.Downloading || it.state is DownloadState.Connecting ||
                it.state is DownloadState.Installing || it.state is DownloadState.Downloaded
    }
    val completed = entries.filter { it.state is DownloadState.Installed }
    val failed = entries.filter { it.state is DownloadState.Failed }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colorScheme.background)
    ) {
        ScreenHeader(
            title = stringResource(R.string.downloads_title),
            subtitle = if (inProgress.isEmpty()) stringResource(R.string.downloads_idle)
            else stringResource(R.string.downloads_in_progress_count, inProgress.size)
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 100.dp)
        ) {
            if (entries.isEmpty()) {
                item { EmptyDownloads() }
            }

            if (inProgress.isNotEmpty()) {
                item { SectionHeader(title = stringResource(R.string.downloads_in_progress)) }
                items(inProgress) { entry ->
                    DownloadCard(entry, onCancelDownload, onRetryDownload)
                }
            }

            if (failed.isNotEmpty()) {
                item { SectionHeader(title = stringResource(R.string.downloads_failed)) }
                items(failed) { entry ->
                    DownloadCard(entry, onCancelDownload, onRetryDownload)
                }
            }

            if (completed.isNotEmpty()) {
                item { SectionHeader(title = stringResource(R.string.downloads_completed)) }
                items(completed) { entry ->
                    DownloadCard(entry, onCancelDownload, onRetryDownload)
                }
            }
        }
    }
}

@Composable
private fun DownloadCard(
    entry: DownloadEntry,
    onCancelDownload: (String) -> Unit,
    onRetryDownload: (AppItem) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val app = entry.app
    val appName = app?.name ?: entry.pkg
    val state = entry.state

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(colorScheme.surfaceContainer)
            .animateContentSize()
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(
                iconUrl = app?.iconUrl ?: "",
                appName = appName,
                sizeDp = 48,
                packageName = app?.packageName
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = appName,
                    style = MaterialTheme.typography.titleMedium.copy(color = colorScheme.onSurface),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val (statusText, statusColor) = when (state) {
                    is DownloadState.Downloading -> "${state.formattedProgress} • ${state.formattedSpeed}" to colorScheme.onSurfaceVariant
                    is DownloadState.Connecting -> stringResource(R.string.downloads_waiting) to colorScheme.onSurfaceVariant
                    is DownloadState.Downloaded -> stringResource(R.string.downloads_ready) to NoxInstallGreen
                    is DownloadState.Installing -> stringResource(R.string.downloads_installing) to colorScheme.primary
                    is DownloadState.Installed -> stringResource(R.string.downloads_installed) to NoxInstallGreen
                    is DownloadState.Failed -> state.error to colorScheme.error
                    else -> "" to colorScheme.onSurfaceVariant
                }
                Text(
                    text = statusText,
                    fontSize = 12.sp,
                    color = statusColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))

            when (state) {
                is DownloadState.Downloading, is DownloadState.Connecting -> {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(colorScheme.surfaceContainerHigh)
                            .clickable { onCancelDownload(entry.pkg) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Cancel",
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                is DownloadState.Downloaded -> if (app != null) {
                    PillButton(
                        text = stringResource(R.string.action_install),
                        container = colorScheme.primary,
                        content = colorScheme.onPrimary,
                        onClick = { onRetryDownload(app) }
                    )
                }
                is DownloadState.Failed -> if (app != null) {
                    PillButton(
                        text = stringResource(R.string.action_retry),
                        container = colorScheme.error.copy(alpha = 0.14f),
                        content = colorScheme.error,
                        onClick = { onRetryDownload(app) }
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = colorScheme.error
                    )
                }
                is DownloadState.Installed -> Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Installed",
                    tint = NoxInstallGreen
                )
                else -> {}
            }
        }

        when (state) {
            is DownloadState.Downloading -> {
                val progress by animateFloatAsState(state.progress, tween(300), label = "dlProgress")
                Spacer(modifier = Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = colorScheme.primary,
                        trackColor = colorScheme.primary.copy(alpha = 0.15f)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "${state.progressPercent}%",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface
                    )
                }
            }
            is DownloadState.Connecting, is DownloadState.Installing -> {
                Spacer(modifier = Modifier.height(12.dp))
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = colorScheme.primary,
                    trackColor = colorScheme.primary.copy(alpha = 0.15f)
                )
            }
            else -> {}
        }
    }
}

@Composable
private fun EmptyDownloads() {
    val colorScheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(80.dp)
                .clip(CircleShape)
                .background(colorScheme.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.DownloadDone,
                contentDescription = null,
                tint = colorScheme.primary,
                modifier = Modifier.size(40.dp)
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.downloads_empty),
            style = MaterialTheme.typography.titleLarge.copy(color = colorScheme.onSurface)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.downloads_empty_sub),
            style = MaterialTheme.typography.bodyMedium.copy(color = colorScheme.onSurfaceVariant)
        )
    }
}

