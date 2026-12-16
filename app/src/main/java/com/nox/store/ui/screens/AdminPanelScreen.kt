package com.nox.store.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nox.store.data.model.AppItem
import com.nox.store.data.model.OwnerRepoItem
import com.nox.store.data.model.RegisteredDeveloper
import com.nox.store.data.model.StoreNotice
import com.nox.store.data.repository.AdminRepository
import com.nox.store.data.repository.AppsRepository
import com.nox.store.data.repository.StoreBackendConfig
import com.nox.store.ui.components.AppIcon
import com.nox.store.ui.theme.NoxError
import com.nox.store.ui.theme.NoxInstallGreen
import com.nox.store.ui.theme.TextMuted
import kotlinx.coroutines.launch

enum class AdminTab(val title: String) {
    OVERVIEW("Overview"),
    APPROVALS("Approvals"),
    NOTICE("Notice Banner"),
    APPS("Moderation"),
    BADGES("Developers"),
    REPORTS("Reports"),
    BUILD_AAB("Build AAB")
}

@Composable
fun AdminPanelScreen(
    adminRepository: AdminRepository,
    appsRepository: AppsRepository,
    ownerToken: String? = null,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val apps by appsRepository.apps.collectAsState()
    val storeNotice by adminRepository.storeNotice.collectAsState()
    val badgesMap by adminRepository.badgesMap.collectAsState()
    val pendingApps by adminRepository.pendingApps.collectAsState()
    val registeredDevelopers by adminRepository.registeredDevelopers.collectAsState()
    val appReports by adminRepository.appReports.collectAsState()
    val ownerRepos by adminRepository.ownerRepos.collectAsState()

    var currentTab by remember { mutableStateOf(AdminTab.OVERVIEW) }
    var noticeTitleInput by remember(storeNotice) { mutableStateOf(storeNotice?.title ?: "STORE ANNOUNCEMENT") }
    var noticeMessageInput by remember(storeNotice) { mutableStateOf(storeNotice?.message ?: "") }
    var noticeTypeInput by remember(storeNotice) { mutableStateOf(storeNotice?.type ?: "INFO") }
    var isPublishingNotice by remember { mutableStateOf(false) }

    var isLoadingPending by remember { mutableStateOf(false) }
    var decidingPkg by remember { mutableStateOf<String?>(null) }
    var isLoadingDevs by remember { mutableStateOf(false) }
    var updatingDev by remember { mutableStateOf<String?>(null) }
    var isLoadingReports by remember { mutableStateOf(false) }
    var isLoadingRepos by remember { mutableStateOf(false) }
    var trackDialogRepo by remember { mutableStateOf<OwnerRepoItem?>(null) }
    var selectedBuildTrack by remember { mutableStateOf("production") }
    var buildingRepoFullName by remember { mutableStateOf<String?>(null) }

    var newDevInput by remember { mutableStateOf("") }
    var actionMessage by remember { mutableStateOf<String?>(null) }

    fun refreshPending() {
        if (isLoadingPending) return
        scope.launch {
            isLoadingPending = true
            try {
                val res = adminRepository.fetchPendingApps(ownerToken)
                res.onFailure { err ->
                    actionMessage = "Pending queue: ${err.message}"
                }
            } finally {
                isLoadingPending = false
            }
        }
    }

    fun refreshDevelopers() {
        if (isLoadingDevs) return
        scope.launch {
            isLoadingDevs = true
            try {
                val res = adminRepository.fetchRegisteredDevelopers(ownerToken)
                res.onFailure { err ->
                    actionMessage = "Developers: ${err.message}"
                }
            } finally {
                isLoadingDevs = false
            }
        }
    }

    fun refreshReports() {
        if (isLoadingReports) return
        scope.launch {
            isLoadingReports = true
            try {
                val res = adminRepository.fetchAppReports(ownerToken)
                res.onFailure { err ->
                    actionMessage = "Reports: ${err.message}"
                }
            } finally {
                isLoadingReports = false
            }
        }
    }

    fun refreshOwnerRepos() {
        if (isLoadingRepos) return
        scope.launch {
            isLoadingRepos = true
            try {
                val res = adminRepository.fetchOwnerRepos(ownerToken)
                res.onFailure { err ->
                    actionMessage = "Repos: ${err.message}"
                }
            } finally {
                isLoadingRepos = false
            }
        }
    }

    LaunchedEffect(currentTab) {
        if (currentTab == AdminTab.APPROVALS) {
            refreshPending()
        } else if (currentTab == AdminTab.BADGES) {
            refreshDevelopers()
        } else if (currentTab == AdminTab.REPORTS) {
            refreshReports()
        } else if (currentTab == AdminTab.BUILD_AAB) {
            refreshOwnerRepos()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colorScheme.background)
    ) {
        // Sticky Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBackClick) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Owner Admin Center",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            color = colorScheme.onSurface
                        )
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = "👑", fontSize = 16.sp)
                }
                Text(
                    text = "Store Governance & Verification (@${AdminRepository.OWNER_USERNAME})",
                    fontSize = 11.sp,
                    color = Color(0xFFFFB300)
                )
            }
        }

        // Action confirmation banner
        if (actionMessage != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(NoxInstallGreen.copy(alpha = 0.2f))
                    .border(1.dp, NoxInstallGreen.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                    .padding(10.dp)
            ) {
                Text(
                    text = actionMessage ?: "",
                    color = colorScheme.onSurface,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Horizontally Scrollable Navigation Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AdminTab.values().forEach { tab ->
                val isSelected = tab == currentTab
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isSelected) colorScheme.primary else colorScheme.surfaceVariant)
                        .border(
                            1.dp,
                            if (isSelected) colorScheme.primary else colorScheme.outline,
                            RoundedCornerShape(16.dp)
                        )
                        .clickable { currentTab = tab }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tab.title,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) colorScheme.onPrimary else colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Tab Content
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)
        ) {
            when (currentTab) {
                AdminTab.OVERVIEW -> {
                    item {
                        AdminOverviewSection(
                            apps = apps,
                            badgesCount = badgesMap.size,
                            currentNotice = storeNotice,
                            onOpenNoticeEditor = { currentTab = AdminTab.NOTICE }
                        )
                    }
                }

                AdminTab.APPROVALS -> {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Pending App Approvals (${pendingApps.size})",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = colorScheme.onSurface
                                    )
                                )
                                Text(
                                    text = "Review apps submitted by community developers",
                                    fontSize = 11.sp,
                                    color = colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { refreshPending() }) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Refresh Pending",
                                    tint = colorScheme.primary
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    if (isLoadingPending) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = colorScheme.primary)
                            }
                        }
                    } else if (pendingApps.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(colorScheme.surfaceVariant)
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No pending apps waiting for review.",
                                    color = colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    } else {
                        items(pendingApps, key = { it.packageName }) { app ->
                            val isDeciding = decidingPkg == app.packageName
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(colorScheme.surfaceVariant)
                                    .border(1.dp, colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                                    .padding(14.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    AppIcon(
                                        iconUrl = app.iconUrl,
                                        appName = app.name,
                                        sizeDp = 46,
                                        packageName = app.packageName
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${app.name} (v${app.latestVersionName})",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            color = colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${app.packageName} • by ${app.developer}",
                                            fontSize = 11.sp,
                                            color = colorScheme.onSurfaceVariant
                                        )
                                        if (!app.githubRepo.isNullOrBlank()) {
                                            Text(
                                                text = "Repo: ${app.githubRepo}",
                                                fontSize = 10.sp,
                                                color = colorScheme.secondary
                                            )
                                        }
                                    }
                                }
                                if (app.summary.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = app.summary,
                                        fontSize = 12.sp,
                                        color = colorScheme.onSurfaceVariant,
                                        maxLines = 2
                                    )
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(NoxInstallGreen)
                                            .clickable(enabled = !isDeciding) {
                                                scope.launch {
                                                    decidingPkg = app.packageName
                                                    val res = adminRepository.decidePendingApp(app.packageName, true, ownerToken)
                                                    decidingPkg = null
                                                    res.onSuccess {
                                                        actionMessage = "✅ Approved ${app.name}! Now live for everyone."
                                                        appsRepository.fetchRemoteCentralRegistry()
                                                    }.onFailure { err ->
                                                        actionMessage = "Failed to approve: ${err.message}"
                                                    }
                                                }
                                            }
                                            .padding(vertical = 9.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Approve", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(NoxError.copy(alpha = 0.18f))
                                            .border(1.dp, NoxError.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                                            .clickable(enabled = !isDeciding) {
                                                scope.launch {
                                                    decidingPkg = app.packageName
                                                    val res = adminRepository.decidePendingApp(app.packageName, false, ownerToken)
                                                    decidingPkg = null
                                                    res.onSuccess {
                                                        actionMessage = "❌ Rejected ${app.name}."
                                                    }.onFailure { err ->
                                                        actionMessage = "Failed to reject: ${err.message}"
                                                    }
                                                }
                                            }
                                            .padding(vertical = 9.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.Close, contentDescription = null, tint = NoxError, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Reject", color = NoxError, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                    }
                }

                AdminTab.NOTICE -> {
                    item {
                        AdminBroadcastSection(
                            currentNotice = storeNotice,
                            titleInput = noticeTitleInput,
                            messageInput = noticeMessageInput,
                            typeInput = noticeTypeInput,
                            isPublishing = isPublishingNotice,
                            hasGitHubToken = !ownerToken.isNullOrBlank(),
                            onTitleChange = { noticeTitleInput = it },
                            onMessageChange = { noticeMessageInput = it },
                            onTypeChange = { noticeTypeInput = it },
                            onSaveNotice = {
                                if (noticeMessageInput.isBlank()) {
                                    actionMessage = "Please enter a notice message first."
                                    return@AdminBroadcastSection
                                }
                                scope.launch {
                                    isPublishingNotice = true
                                    val notice = StoreNotice(
                                        title = noticeTitleInput.trim().ifBlank { "STORE ANNOUNCEMENT" },
                                        message = noticeMessageInput.trim(),
                                        type = noticeTypeInput
                                    )
                                    val result = adminRepository.publishNoticeToGitHub(notice, ownerToken)
                                    isPublishingNotice = false
                                    result.onSuccess { syncedRemote ->
                                        actionMessage = if (syncedRemote) {
                                            "📢 Notice banner published live to GitHub & all store users!"
                                        } else {
                                            "📢 Notice banner saved locally! (Sign in with GitHub Device Code to sync to all users)"
                                        }
                                    }.onFailure { err ->
                                        actionMessage = "Saved locally, but GitHub sync failed: ${err.message}"
                                    }
                                }
                            },
                            onClearNotice = {
                                scope.launch {
                                    isPublishingNotice = true
                                    val result = adminRepository.publishNoticeToGitHub(null, ownerToken)
                                    isPublishingNotice = false
                                    noticeMessageInput = ""
                                    result.onSuccess { syncedRemote ->
                                        actionMessage = if (syncedRemote) {
                                            "Notice banner cleared globally on GitHub."
                                        } else {
                                            "Local notice banner cleared."
                                        }
                                    }
                                }
                            }
                        )
                    }
                }

                AdminTab.APPS -> {
                    item {
                        Text(
                            text = "Manage Live Store Apps (${apps.size})",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = colorScheme.onSurface
                            )
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    items(apps) { app ->
                        AdminAppRow(
                            app = app,
                            onToggleFeatured = {
                                scope.launch {
                                    val res = adminRepository.manageLiveApp(app.packageName, "toggle_featured", ownerToken)
                                    res.onSuccess {
                                        actionMessage = if (!app.isFeatured) "⭐ ${app.name} set as Featured live!" else "Unfeatured ${app.name} live"
                                        appsRepository.fetchRemoteCentralRegistry()
                                    }.onFailure { err ->
                                        actionMessage = "Moderation error: ${err.message}"
                                    }
                                }
                            },
                            onRemoveApp = {
                                scope.launch {
                                    val res = adminRepository.manageLiveApp(app.packageName, "remove", ownerToken)
                                    res.onSuccess {
                                        actionMessage = "🗑️ ${app.name} delisted live from Nox Store"
                                        appsRepository.fetchRemoteCentralRegistry()
                                    }.onFailure { err ->
                                        actionMessage = "Remove error: ${err.message}"
                                    }
                                }
                            }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }

                AdminTab.BADGES -> {
                    item {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Developer Accounts (${registeredDevelopers.size})",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = colorScheme.onSurface
                                        )
                                    )
                                    Text(
                                        text = "Verify, set rank, grant auto-approve, or suspend accounts",
                                        fontSize = 11.sp,
                                        color = colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { refreshDevelopers() }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = "Refresh Developers",
                                        tint = colorScheme.primary
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(12.dp))

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(colorScheme.surfaceVariant)
                                    .border(1.dp, colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BasicTextField(
                                    value = newDevInput,
                                    onValueChange = { newDevInput = it },
                                    modifier = Modifier.weight(1f),
                                    textStyle = TextStyle(
                                        color = colorScheme.onSurface,
                                        fontSize = 13.sp
                                    ),
                                    cursorBrush = SolidColor(colorScheme.secondary),
                                    singleLine = true,
                                    decorationBox = { innerTextField ->
                                        if (newDevInput.isEmpty()) {
                                            Text(
                                                text = "Add / verify GitHub username...",
                                                color = colorScheme.onSurfaceVariant,
                                                fontSize = 13.sp
                                            )
                                        }
                                        innerTextField()
                                    }
                                )

                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colorScheme.primary)
                                        .clickable {
                                            val trimmed = newDevInput.trim().removePrefix("@")
                                            if (trimmed.isNotBlank()) {
                                                scope.launch {
                                                    val res = adminRepository.updateDeveloperControl(
                                                        username = trimmed,
                                                        isVerified = true,
                                                        badgeLevel = "Verified Partner",
                                                        isBanned = false,
                                                        isTrusted = false,
                                                        ownerToken = ownerToken
                                                    )
                                                    res.onSuccess {
                                                        actionMessage = "Verified developer @$trimmed"
                                                        newDevInput = ""
                                                        refreshDevelopers()
                                                    }.onFailure { err ->
                                                        actionMessage = "Error: ${err.message}"
                                                    }
                                                }
                                            }
                                        }
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = "Add Dev",
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))
                        }
                    }

                    if (isLoadingDevs) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = colorScheme.primary)
                            }
                        }
                    } else {
                        val mergedDevs = buildList {
                            val seen = mutableSetOf<String>()
                            registeredDevelopers.forEach { dev ->
                                if (seen.add(dev.username.lowercase())) add(dev)
                            }
                            val fallbackNames = (listOf(AdminRepository.OWNER_USERNAME) +
                                badgesMap.keys +
                                apps.mapNotNull { it.githubRepo?.split("/")?.firstOrNull() })
                            fallbackNames.forEach { uname ->
                                if (uname.isNotBlank() && seen.add(uname.lowercase())) {
                                    val b = adminRepository.getDeveloperBadge(uname)
                                    add(
                                        RegisteredDeveloper(
                                            username = uname,
                                            displayName = uname,
                                            isVerified = b.isVerified,
                                            badgeLevel = b.level
                                        )
                                    )
                                }
                            }
                        }

                        items(mergedDevs, key = { it.username.lowercase() }) { dev ->
                            val isOwner = adminRepository.isOwner(dev.username)
                            val appCount = apps.count {
                                it.githubRepo?.split("/")?.firstOrNull()?.equals(dev.username, ignoreCase = true) == true
                            }
                            AdminDeveloperControlCard(
                                dev = dev,
                                appCount = appCount,
                                isOwner = isOwner,
                                isUpdating = updatingDev.equals(dev.username, ignoreCase = true),
                                onUpdate = { isVerified, level, isBanned, isTrusted ->
                                    scope.launch {
                                        updatingDev = dev.username
                                        val res = adminRepository.updateDeveloperControl(
                                            username = dev.username,
                                            isVerified = isVerified,
                                            badgeLevel = level,
                                            isBanned = isBanned,
                                            isTrusted = isTrusted,
                                            ownerToken = ownerToken
                                        )
                                        updatingDev = null
                                        res.onSuccess {
                                            actionMessage = "Updated @${dev.username} ($level)"
                                            appsRepository.fetchRemoteCentralRegistry()
                                        }.onFailure { err ->
                                            actionMessage = "Update failed: ${err.message}"
                                        }
                                    }
                                }
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                    }
                }

                AdminTab.REPORTS -> {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "User App Reports (${appReports.size})",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = colorScheme.onSurface
                                    )
                                )
                                Text(
                                    text = "Review broken links, bugs, or policy reports from users",
                                    fontSize = 11.sp,
                                    color = colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { refreshReports() }) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Refresh Reports",
                                    tint = colorScheme.primary
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    if (isLoadingReports) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = colorScheme.primary)
                            }
                        }
                    } else if (appReports.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(colorScheme.surfaceVariant)
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No user reports right now.",
                                    color = colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    } else {
                        items(appReports, key = { it.id }) { report ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(colorScheme.surfaceVariant)
                                    .border(1.dp, NoxError.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                                    .padding(14.dp)
                            ) {
                                Text(
                                    text = "${report.appName} (${report.packageName})",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Reason: ${report.reason}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = NoxError
                                )
                                if (report.details.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = report.details,
                                        fontSize = 12.sp,
                                        color = colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(colorScheme.background)
                                            .border(1.dp, colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                                            .clickable {
                                                scope.launch {
                                                    adminRepository.dismissAppReport(report.id, ownerToken)
                                                    actionMessage = "Dismissed report for ${report.appName}"
                                                }
                                            }
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("Dismiss", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = colorScheme.onSurface)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(NoxError.copy(alpha = 0.18f))
                                            .border(1.dp, NoxError.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                            .clickable {
                                                scope.launch {
                                                    adminRepository.manageLiveApp(report.packageName, "remove", ownerToken)
                                                    adminRepository.dismissAppReport(report.id, ownerToken)
                                                    appsRepository.fetchRemoteCentralRegistry()
                                                    actionMessage = "Delisted ${report.appName} from Store"
                                                }
                                            }
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("Delist App", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = NoxError)
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                    }
                }

                AdminTab.BUILD_AAB -> {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "My GitHub Repositories",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colorScheme.onSurface
                                )
                                Text(
                                    text = "Repos with new .aab updates appear at the top",
                                    fontSize = 11.sp,
                                    color = colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = if (isLoadingRepos) "Loading..." else "Refresh",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = colorScheme.primary,
                                modifier = Modifier.clickable(enabled = !isLoadingRepos) { refreshOwnerRepos() }
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    if (isLoadingRepos && ownerRepos.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(26.dp))
                            }
                        }
                    } else if (ownerRepos.isNotEmpty()) {
                        items(ownerRepos, key = { it.fullName }) { repo ->
                            val isBuildingThis = buildingRepoFullName == repo.fullName
                            val statusText = when {
                                repo.hasNewUpdate -> "NEW AAB UPDATE"
                                repo.hasAab && !repo.isPublished -> "AAB READY"
                                repo.hasAab && repo.isPublished -> "RELEASED"
                                else -> "NO AAB YET"
                            }
                            val statusColor = when {
                                repo.hasNewUpdate -> Color(0xFF10B981)
                                repo.hasAab && !repo.isPublished -> colorScheme.primary
                                repo.hasAab && repo.isPublished -> colorScheme.secondary
                                else -> colorScheme.onSurfaceVariant
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(colorScheme.surfaceVariant)
                                    .border(
                                        1.dp,
                                        if (repo.hasNewUpdate) Color(0xFF10B981).copy(alpha = 0.6f) else colorScheme.outline,
                                        RoundedCornerShape(14.dp)
                                    )
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = repo.publishedAppName.ifBlank { repo.name },
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colorScheme.onSurface
                                        )
                                        Text(
                                            text = repo.fullName + if (repo.releaseTag.isNotBlank()) " • ${repo.releaseTag}" else "",
                                            fontSize = 11.sp,
                                            color = colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(statusColor.copy(alpha = 0.16f))
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = statusText,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = statusColor
                                        )
                                    }
                                }
                                if (repo.aabName.isNotBlank() || repo.publishedVersion.isNotBlank()) {
                                    Text(
                                        text = buildString {
                                            if (repo.aabName.isNotBlank()) append("AAB: ${repo.aabName}")
                                            if (repo.publishedVersion.isNotBlank()) {
                                                if (isNotEmpty()) append(" • ")
                                                append("Store: v${repo.publishedVersion}")
                                            }
                                        },
                                        fontSize = 11.sp,
                                        color = colorScheme.onSurfaceVariant
                                    )
                                }
                                Button(
                                    onClick = {
                                        selectedBuildTrack = "production"
                                        trackDialogRepo = repo
                                    },
                                    enabled = repo.hasAab && (!repo.isPublished || repo.hasNewUpdate) && !isBuildingThis,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        when {
                                            isBuildingThis -> "Starting Build..."
                                            repo.hasNewUpdate -> "Build & Push Update"
                                            repo.hasAab && repo.isPublished -> "Released (v${repo.publishedVersion.ifBlank { repo.releaseTag.removePrefix("v") }})"
                                            repo.hasAab -> "Build & Push to Store"
                                            else -> "No .aab in Releases"
                                        }
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.height(6.dp))
                        var sourceRepo by remember { mutableStateOf("shahin0964/") }
                        var aabUrl by remember { mutableStateOf("") }
                        var appNameInput by remember { mutableStateOf("") }
                        var categoryInput by remember { mutableStateOf("Tools") }
                        var trackInput by remember { mutableStateOf("production") }
                        var summaryInput by remember { mutableStateOf("") }
                        var isTriggering by remember { mutableStateOf(false) }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(colorScheme.surfaceVariant)
                                .border(1.dp, colorScheme.outline, RoundedCornerShape(18.dp))
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Nox Build Engine (AAB → Split APKs)",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = colorScheme.onSurface
                            )
                            Text(
                                text = "Builds signed Split APKs (.apks) & Universal APK from your repo's .aab using your Nox Studios universal keystore, then publishes to Nox Store.",
                                fontSize = 12.sp,
                                color = colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = sourceRepo,
                                onValueChange = { sourceRepo = it },
                                label = { Text("Source GitHub Repo (owner/name) *") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = aabUrl,
                                onValueChange = { aabUrl = it },
                                label = { Text("Direct .aab URL (optional; auto-finds latest release)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = appNameInput,
                                onValueChange = { appNameInput = it },
                                label = { Text("App Name (optional)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = categoryInput,
                                    onValueChange = { categoryInput = it },
                                    label = { Text("Category") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = trackInput,
                                    onValueChange = { trackInput = it },
                                    label = { Text("Track (production/beta)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            OutlinedTextField(
                                value = summaryInput,
                                onValueChange = { summaryInput = it },
                                label = { Text("Short Summary (optional)") },
                                modifier = Modifier.fillMaxWidth(),
                                maxLines = 2
                            )
                            Button(
                                onClick = {
                                    if (sourceRepo.isBlank() || (sourceRepo.trim().uppercase() != "AUTO" && !sourceRepo.contains("/"))) {
                                        actionMessage = "Valid source repo (owner/name or AUTO) required"
                                        return@Button
                                    }
                                    isTriggering = true
                                    scope.launch {
                                        val res = adminRepository.triggerBuildEngineFromAab(
                                            sourceRepo = sourceRepo,
                                            aabUrl = aabUrl,
                                            appName = appNameInput,
                                            category = categoryInput,
                                            releaseTrack = trackInput,
                                            summary = summaryInput,
                                            ownerToken = ownerToken
                                        )
                                        isTriggering = false
                                        actionMessage = res.fold(
                                            onSuccess = { "Nox Build Engine started for $sourceRepo! Check GitHub Actions." },
                                            onFailure = { "Build trigger failed: ${it.message}" }
                                        )
                                    }
                                },
                                enabled = !isTriggering,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(if (isTriggering) "Starting Build Engine..." else "Build & Publish from AAB")
                            }
                            Button(
                                onClick = {
                                    isTriggering = true
                                    scope.launch {
                                        val res = adminRepository.triggerBuildEngineFromAab(
                                            sourceRepo = "AUTO",
                                            ownerToken = ownerToken
                                        )
                                        isTriggering = false
                                        actionMessage = res.fold(
                                            onSuccess = { "Auto-scan started for all published apps!" },
                                            onFailure = { "Auto-scan failed: ${it.message}" }
                                        )
                                    }
                                },
                                enabled = !isTriggering,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Auto-Check All Published Apps")
                            }
                        }
                    }
                }
            }
        }
    }

    val targetRepo = trackDialogRepo
    if (targetRepo != null) {
        val tracks = listOf(
            Triple("production", "Full Release (Stable)", "Final stable version for all users"),
            Triple("beta", "Beta", "Pre-release testing build with BETA badge"),
            Triple("alpha", "Alpha", "Early internal testing build with ALPHA badge")
        )
        AlertDialog(
            onDismissRequest = { trackDialogRepo = null },
            title = { Text("Select Release Track") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Choose release type for ${targetRepo.publishedAppName.ifBlank { targetRepo.name }}:",
                        fontSize = 13.sp,
                        color = colorScheme.onSurfaceVariant
                    )
                    tracks.forEach { (value, label, desc) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { selectedBuildTrack = value }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedBuildTrack == value,
                                onClick = { selectedBuildTrack = value }
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text(desc, fontSize = 11.sp, color = colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val repo = targetRepo
                        val track = selectedBuildTrack
                        trackDialogRepo = null
                        buildingRepoFullName = repo.fullName
                        scope.launch {
                            val res = adminRepository.triggerBuildEngineFromAab(
                                sourceRepo = repo.fullName,
                                aabUrl = repo.aabUrl,
                                appName = repo.publishedAppName.ifBlank { repo.name },
                                releaseTrack = track,
                                ownerToken = ownerToken
                            )
                            buildingRepoFullName = null
                            actionMessage = res.fold(
                                onSuccess = { "Build started ($track) for ${repo.name}! Check GitHub Actions." },
                                onFailure = { "Build failed: ${it.message}" }
                            )
                        }
                    }
                ) {
                    Text("Start Build & Push")
                }
            },
            dismissButton = {
                TextButton(onClick = { trackDialogRepo = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun AdminOverviewSection(
    apps: List<AppItem>,
    badgesCount: Int,
    currentNotice: StoreNotice?,
    onOpenNoticeEditor: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val totalDownloads = apps.sumOf { it.realDownloads }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF332066), Color(0xFF1B1938), Color(0xFF101222))
                    )
                )
                .border(1.dp, Color(0xFFFFB300).copy(alpha = 0.4f), RoundedCornerShape(20.dp))
                .padding(20.dp)
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(text = "👑", fontSize = 24.sp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Store Governance Active",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Admin permissions granted to @${AdminRepository.OWNER_USERNAME}",
                            color = Color(0xFFFFB300),
                            fontSize = 11.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    StatPill(title = "Live Apps", value = "${apps.size}")
                    StatPill(title = "Total Downloads", value = "$totalDownloads")
                    StatPill(title = "Dev Badges", value = "$badgesCount")
                }
            }
        }

        // Direct Shortcut Card for Notice Banner
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(colorScheme.surfaceVariant)
                .border(1.dp, colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                .clickable { onOpenNoticeEditor() }
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Campaign,
                    contentDescription = null,
                    tint = colorScheme.secondary,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Store Notice Banner",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = colorScheme.onSurface
                    )
                    Text(
                        text = if (currentNotice != null && currentNotice.message.isNotBlank()) {
                            "Active: ${currentNotice.message}"
                        } else {
                            "Tap to publish an announcement banner across Nox Store"
                        },
                        fontSize = 11.sp,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = colorScheme.secondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun StatPill(title: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Text(
            text = title,
            fontSize = 11.sp,
            color = TextMuted
        )
    }
}

@Composable
fun AdminAppRow(
    app: AppItem,
    onToggleFeatured: () -> Unit,
    onRemoveApp: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colorScheme.surfaceVariant)
            .border(1.dp, colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppIcon(iconUrl = app.iconUrl, appName = app.name, sizeDp = 44, packageName = app.packageName)

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.name,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = colorScheme.onSurface
            )
            Text(
                text = "v${app.latestVersionName} • ${app.packageName}",
                fontSize = 11.sp,
                color = colorScheme.onSurfaceVariant
            )
        }

        IconButton(onClick = onToggleFeatured) {
            Icon(
                imageVector = if (app.isFeatured) Icons.Filled.Star else Icons.Rounded.StarBorder,
                contentDescription = "Feature App",
                tint = if (app.isFeatured) Color(0xFFFFB300) else colorScheme.onSurfaceVariant
            )
        }

        IconButton(onClick = onRemoveApp) {
            Icon(
                imageVector = Icons.Rounded.Delete,
                contentDescription = "Delist",
                tint = colorScheme.error
            )
        }
    }
}

@Composable
fun AdminDevBadgeCard(
    username: String,
    badge: com.nox.store.data.model.DeveloperBadgeData,
    isOwner: Boolean,
    onBadgeUpdate: (Boolean, String) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    var isVerified by remember(badge.isVerified) { mutableStateOf(badge.isVerified) }
    var selectedLevel by remember(badge.level) { mutableStateOf(badge.level) }

    val levels = if (isOwner) listOf("Store Founder") else listOf("Starter", "Pro Dev", "Elite Dev")

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colorScheme.surfaceVariant)
            .border(1.dp, colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "@$username",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = colorScheme.onSurface
                    )

                    if (isVerified) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Rounded.Verified,
                            contentDescription = "Verified",
                            tint = if (isOwner) Color(0xFFFFB300) else colorScheme.secondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isOwner) Color(0xFFFFB300).copy(alpha = 0.2f) else colorScheme.primary.copy(alpha = 0.2f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = selectedLevel,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isOwner) Color(0xFFFFB300) else colorScheme.secondary
                        )
                    }
                }

                if (!isOwner) {
                    Switch(
                        checked = isVerified,
                        onCheckedChange = {
                            isVerified = it
                            onBadgeUpdate(it, selectedLevel)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = colorScheme.primary
                        )
                    )
                }
            }

            if (!isOwner) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    levels.forEach { level ->
                        val isSel = level == selectedLevel
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isSel) colorScheme.primary else colorScheme.outline)
                                .clickable {
                                    selectedLevel = level
                                    onBadgeUpdate(isVerified, level)
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = level,
                                fontSize = 11.sp,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSel) colorScheme.onPrimary else colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }

    val targetRepo = trackDialogRepo
    if (targetRepo != null) {
        val tracks = listOf(
            Triple("production", "Full Release (Stable)", "Final stable version for all users"),
            Triple("beta", "Beta", "Pre-release testing build with BETA badge"),
            Triple("alpha", "Alpha", "Early internal testing build with ALPHA badge")
        )
        AlertDialog(
            onDismissRequest = { trackDialogRepo = null },
            title = { Text("Select Release Track") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Choose release type for ${targetRepo.publishedAppName.ifBlank { targetRepo.name }}:",
                        fontSize = 13.sp,
                        color = colorScheme.onSurfaceVariant
                    )
                    tracks.forEach { (value, label, desc) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { selectedBuildTrack = value }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedBuildTrack == value,
                                onClick = { selectedBuildTrack = value }
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text(desc, fontSize = 11.sp, color = colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val repo = targetRepo
                        val track = selectedBuildTrack
                        trackDialogRepo = null
                        buildingRepoFullName = repo.fullName
                        scope.launch {
                            val res = adminRepository.triggerBuildEngineFromAab(
                                sourceRepo = repo.fullName,
                                aabUrl = repo.aabUrl,
                                appName = repo.publishedAppName.ifBlank { repo.name },
                                releaseTrack = track,
                                ownerToken = ownerToken
                            )
                            buildingRepoFullName = null
                            actionMessage = res.fold(
                                onSuccess = { "Build started ($track) for ${repo.name}! Check GitHub Actions." },
                                onFailure = { "Build failed: ${it.message}" }
                            )
                        }
                    }
                ) {
                    Text("Start Build & Push")
                }
            },
            dismissButton = {
                TextButton(onClick = { trackDialogRepo = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun AdminBroadcastSection(
    currentNotice: StoreNotice?,
    titleInput: String,
    messageInput: String,
    typeInput: String,
    isPublishing: Boolean,
    hasGitHubToken: Boolean,
    onTitleChange: (String) -> Unit,
    onMessageChange: (String) -> Unit,
    onTypeChange: (String) -> Unit,
    onSaveNotice: () -> Unit,
    onClearNotice: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme

    Column {
        Text(
            text = "Store-wide Notice Banner",
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                color = colorScheme.onSurface
            )
        )
        Text(
            text = if (hasGitHubToken) {
                "Publishes directly to GitHub registry (apps.json) so ALL users see this banner."
            } else {
                "Saves locally. Connect with GitHub Device Code in Developer Studio to push live to all users."
            },
            fontSize = 11.sp,
            color = colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(14.dp))

        Text(text = "Banner Title", fontSize = 12.sp, color = colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(4.dp))
        BasicInputBox(
            value = titleInput,
            onValueChange = onTitleChange,
            placeholder = "e.g. STORE ANNOUNCEMENT"
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(text = "Notice Message", fontSize = 12.sp, color = colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(4.dp))
        BasicInputBox(
            value = messageInput,
            onValueChange = onMessageChange,
            placeholder = "e.g. Welcome to Nox Store! New updates available.",
            singleLine = false
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(text = "Banner Style", fontSize = 12.sp, color = colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(6.dp))
        val types = listOf("INFO" to "Announcement 📢", "UPDATE" to "Update 🚀", "WARNING" to "Alert ⚠️")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            types.forEach { (key, label) ->
                val isSelected = typeInput.equals(key, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isSelected) colorScheme.primary else colorScheme.surfaceVariant)
                        .border(1.dp, if (isSelected) colorScheme.primary else colorScheme.outline, RoundedCornerShape(14.dp))
                        .clickable { onTypeChange(key) }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = label,
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) colorScheme.onPrimary else colorScheme.onSurface
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isPublishing) colorScheme.outline else NoxInstallGreen)
                    .clickable(enabled = !isPublishing) { onSaveNotice() }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                if (isPublishing) {
                    CircularProgressIndicator(
                        color = Color.White,
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(
                        text = "Publish Notice Banner 📢",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }

            if (currentNotice != null || messageInput.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(colorScheme.surfaceVariant)
                        .border(1.dp, colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                        .clickable(enabled = !isPublishing) { onClearNotice() }
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = "Clear Notice",
                        color = colorScheme.onSurfaceVariant,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminDeveloperControlCard(
    dev: RegisteredDeveloper,
    appCount: Int,
    isOwner: Boolean,
    isUpdating: Boolean,
    onUpdate: (isVerified: Boolean, level: String, isBanned: Boolean, isTrusted: Boolean) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val levels = listOf("Starter", "Rising Dev", "Trusted Studio", "Verified Partner")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colorScheme.surfaceVariant)
            .border(
                1.dp,
                when {
                    dev.isBanned -> NoxError.copy(alpha = 0.6f)
                    isOwner -> Color(0xFFFFB300).copy(alpha = 0.5f)
                    else -> colorScheme.outline
                },
                RoundedCornerShape(16.dp)
            )
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppIcon(
                iconUrl = dev.avatarUrl,
                appName = dev.studioName.ifBlank { dev.displayName.ifBlank { dev.username } },
                sizeDp = 42
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = dev.studioName.ifBlank { dev.displayName.ifBlank { "@${dev.username}" } },
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = colorScheme.onSurface
                    )
                    if (dev.isVerified || isOwner) {
                        Spacer(modifier = Modifier.width(5.dp))
                        Icon(
                            imageVector = Icons.Rounded.Verified,
                            contentDescription = "Verified",
                            tint = if (isOwner) Color(0xFFFFB300) else colorScheme.secondary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    if (dev.isBanned) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "BANNED",
                            color = NoxError,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
                Text(
                    text = "@${dev.username} • ${if (isOwner) "Store Founder" else dev.badgeLevel} • $appCount apps",
                    fontSize = 11.sp,
                    color = colorScheme.onSurfaceVariant
                )
                val meta = listOfNotNull(
                    dev.email.takeIf { it.isNotBlank() },
                    dev.location.takeIf { it.isNotBlank() }
                ).joinToString(" • ")
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        fontSize = 10.sp,
                        color = colorScheme.secondary
                    )
                }
            }

            if (!isOwner) {
                Switch(
                    checked = dev.isVerified,
                    enabled = !isUpdating,
                    onCheckedChange = { checked ->
                        onUpdate(checked, dev.badgeLevel, dev.isBanned, dev.isTrusted)
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = colorScheme.secondary
                    )
                )
            }
        }

        if (!isOwner) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                levels.forEach { lvl ->
                    val isSelected = dev.badgeLevel == lvl
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) colorScheme.primary else colorScheme.background)
                            .border(
                                1.dp,
                                if (isSelected) colorScheme.primary else colorScheme.outline,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable(enabled = !isUpdating) {
                                onUpdate(dev.isVerified, lvl, dev.isBanned, dev.isTrusted)
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = lvl,
                            fontSize = 10.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) colorScheme.onPrimary else colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (dev.isTrusted) NoxInstallGreen.copy(alpha = 0.2f)
                            else colorScheme.background
                        )
                        .border(
                            1.dp,
                            if (dev.isTrusted) NoxInstallGreen else colorScheme.outline,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable(enabled = !isUpdating) {
                            onUpdate(dev.isVerified, dev.badgeLevel, dev.isBanned, !dev.isTrusted)
                        }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (dev.isTrusted) "Trusted: Auto-Approve ON" else "Auto-Approve OFF",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (dev.isTrusted) NoxInstallGreen else colorScheme.onSurfaceVariant
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (dev.isBanned) NoxInstallGreen.copy(alpha = 0.18f)
                            else NoxError.copy(alpha = 0.16f)
                        )
                        .border(
                            1.dp,
                            if (dev.isBanned) NoxInstallGreen else NoxError.copy(alpha = 0.6f),
                            RoundedCornerShape(10.dp)
                        )
                        .clickable(enabled = !isUpdating) {
                            onUpdate(dev.isVerified, dev.badgeLevel, !dev.isBanned, dev.isTrusted)
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (dev.isBanned) "Unban" else "Ban",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (dev.isBanned) NoxInstallGreen else NoxError
                    )
                }
            }
        }
    }
}
