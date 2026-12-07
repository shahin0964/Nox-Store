package com.nox.store.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nox.store.R
import com.nox.store.data.model.AppItem
import com.nox.store.data.model.DownloadState
import com.nox.store.ui.components.AppCardRow
import com.nox.store.ui.components.PillButton
import com.nox.store.ui.components.ScreenHeader
import com.nox.store.ui.components.SectionHeader
import com.nox.store.ui.theme.NoxInstallGreen
import java.text.DecimalFormat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdatesScreen(
    apps: List<AppItem>,
    downloadStates: Map<String, DownloadState>,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onAppClick: (AppItem) -> Unit,
    onUpdateApp: (AppItem) -> Unit,
    onUpdateAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val pendingUpdates = apps.filter { it.hasUpdate && it.isCompatible }
    val upToDateApps = apps.filter { it.isInstalled && !it.hasUpdate }
    val totalUpdateBytes = pendingUpdates.sumOf { it.sizeBytes }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colorScheme.background)
    ) {
        ScreenHeader(
            title = stringResource(R.string.updates_title),
            subtitle = if (pendingUpdates.isEmpty()) stringResource(R.string.updates_none)
            else pluralStringResource(R.plurals.updates_pending, pendingUpdates.size, pendingUpdates.size)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(colorScheme.surfaceContainerHigh)
                    .clickable(enabled = !isRefreshing) { onRefresh() },
                contentAlignment = Alignment.Center
            ) {
                if (isRefreshing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = colorScheme.primary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Check for updates",
                        tint = colorScheme.onSurface,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 100.dp)
        ) {
            // Auto-update status card
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(NoxInstallGreen.copy(alpha = 0.10f))
                        .border(1.dp, NoxInstallGreen.copy(alpha = 0.25f), RoundedCornerShape(18.dp))
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(NoxInstallGreen.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Security,
                            contentDescription = null,
                            tint = NoxInstallGreen,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.updates_auto_on),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.updates_auto_on_sub),
                            fontSize = 12.sp,
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (pendingUpdates.isNotEmpty()) {
                // Update-all bar (Play style)
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 16.dp, top = 18.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.updates_available),
                                style = MaterialTheme.typography.titleLarge.copy(color = colorScheme.onSurface)
                            )
                            if (totalUpdateBytes > 0) {
                                Text(
                                    text = stringResource(R.string.updates_total, formatBytes(totalUpdateBytes)),
                                    style = MaterialTheme.typography.bodyMedium.copy(color = colorScheme.onSurfaceVariant)
                                )
                            }
                        }
                        PillButton(
                            text = stringResource(R.string.action_update_all),
                            container = colorScheme.primary,
                            content = colorScheme.onPrimary,
                            onClick = onUpdateAll
                        )
                    }
                }

                items(pendingUpdates) { app ->
                    val state = downloadStates[app.packageName] ?: DownloadState.Idle
                    Column(modifier = Modifier.padding(horizontal = 8.dp)) {
                        AppCardRow(
                            app = app,
                            downloadState = state,
                            onClick = { onAppClick(app) },
                            onActionClick = { onUpdateApp(app) }
                        )
                        if (app.changelog.isNotEmpty()) {
                            WhatsNew(app = app)
                        }
                    }
                }
            } else {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 32.dp, vertical = 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(80.dp)
                                .clip(CircleShape)
                                .background(NoxInstallGreen.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = NoxInstallGreen,
                                modifier = Modifier.size(42.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = stringResource(R.string.updates_caught_up),
                            style = MaterialTheme.typography.titleLarge.copy(color = colorScheme.onSurface)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.updates_caught_up_sub),
                            style = MaterialTheme.typography.bodyMedium.copy(color = colorScheme.onSurfaceVariant)
                        )
                    }
                }
            }

            if (upToDateApps.isNotEmpty()) {
                item {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        color = colorScheme.outline.copy(alpha = 0.6f),
                        thickness = 0.5.dp
                    )
                    SectionHeader(
                        title = stringResource(R.string.updates_installed),
                        subtitle = stringResource(R.string.updates_installed_sub, upToDateApps.size)
                    )
                }

                items(upToDateApps) { app ->
                    val state = downloadStates[app.packageName] ?: DownloadState.Idle
                    AppCardRow(
                        app = app,
                        downloadState = state,
                        onClick = { onAppClick(app) },
                        // Installed + no update => handler opens the app
                        onActionClick = { onUpdateApp(app) },
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }
            }
        }
        }
    }
}

/** Expandable "What's new" changelog, like the Play Store updates list. */
@Composable
private fun WhatsNew(app: AppItem) {
    val colorScheme = MaterialTheme.colorScheme
    var expanded by remember { mutableStateOf(false) }
    val arrowRotation by animateFloatAsState(if (expanded) 180f else 0f, label = "whatsNewArrow")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 82.dp, end = 12.dp, bottom = 6.dp)
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable { expanded = !expanded }
                .padding(vertical = 4.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = stringResource(R.string.whats_new, app.latestVersionName),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.primary
            )
            Icon(
                imageVector = Icons.Rounded.ExpandMore,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = colorScheme.primary,
                modifier = Modifier
                    .size(18.dp)
                    .rotate(arrowRotation)
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(
                modifier = Modifier.padding(start = 4.dp, top = 2.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                app.changelog.forEach { line ->
                    Text(
                        text = "• $line",
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun formatBytes(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) "${DecimalFormat("#.#").format(mb)} MB" else "${bytes / 1024} KB"
}
