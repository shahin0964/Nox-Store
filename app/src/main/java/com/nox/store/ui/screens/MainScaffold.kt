package com.nox.store.ui.screens

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import com.nox.store.ui.play.PlayAccountDialog
import com.nox.store.ui.play.PlayBrowseScreen
import com.nox.store.ui.play.PlaySearchScreen
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nox.store.data.model.AppItem
import com.nox.store.data.model.DownloadState
import com.nox.store.data.repository.AdminRepository
import com.nox.store.data.repository.AppsRepository
import com.nox.store.data.repository.DeveloperRepository
import com.nox.store.data.repository.DownloadManager
import com.nox.store.data.repository.SettingsRepository
import com.nox.store.data.repository.UserPrefsRepository
import com.nox.store.NoxStoreApp
import com.nox.store.R
import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import com.nox.store.ui.theme.NoxAccentPink

enum class StoreTab(val label: String, val icon: ImageVector, val inBottomBar: Boolean) {
    GAMES("Games", Icons.Rounded.SportsEsports, true),
    APPS("Apps", Icons.Rounded.Apps, true),
    SEARCH("Search", Icons.Rounded.Search, true),
    UPDATES("Updates", Icons.Rounded.SystemUpdate, true),
    DOWNLOADS("Downloads", Icons.Rounded.Download, false),
    SETTINGS("Settings", Icons.Rounded.Settings, false)
}

@Composable
fun MainScaffold(
    appsRepository: AppsRepository,
    downloadManager: DownloadManager,
    settingsRepository: SettingsRepository,
    developerRepository: DeveloperRepository,
    adminRepository: AdminRepository,
    modifier: Modifier = Modifier,
    userPrefsRepository: UserPrefsRepository = NoxStoreApp.instance.userPrefsRepository,
    initialPackageName: String? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val apps by appsRepository.apps.collectAsState()
    val isRefreshing by appsRepository.isRefreshing.collectAsState()
    val downloadStates by downloadManager.downloadStates.collectAsState()
    val settings by settingsRepository.settings.collectAsState()
    val storeNotice by adminRepository.storeNotice.collectAsState()
    val developerProfile by developerRepository.developerProfile.collectAsState()
    val wishlist by userPrefsRepository.wishlist.collectAsState()
    val recentSearches by userPrefsRepository.recentSearches.collectAsState()

    var currentTab by remember { mutableStateOf(StoreTab.APPS) }
    var showAccount by remember { mutableStateOf(false) }
    var selectedAppDetail by remember { mutableStateOf<AppItem?>(null) }
    var showDeveloperStudio by remember { mutableStateOf(false) }
    var showAdminPanel by remember { mutableStateOf(false) }
    var deepLinkHandled by remember { mutableStateOf(false) }

    LaunchedEffect(apps, initialPackageName) {
        if (!deepLinkHandled && !initialPackageName.isNullOrBlank()) {
            val match = apps.firstOrNull { it.packageName.equals(initialPackageName, ignoreCase = true) }
            if (match != null) {
                selectedAppDetail = match
                deepLinkHandled = true
            }
        }
    }

    // Real-time refresh whenever the user returns to Nox Store (e.g., after uninstalling or installing an app)
    var lastRemoteSyncMs by remember { mutableStateOf(System.currentTimeMillis()) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                appsRepository.refreshInstalledStatus()
                val now = System.currentTimeMillis()
                if (now - lastRemoteSyncMs > 600_000L) {
                    lastRemoteSyncMs = now
                    appsRepository.fetchRemoteCentralRegistry()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Real-time BroadcastReceiver for package install / uninstall / update events
    DisposableEffect(context) {
        val packageReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val pkg = intent?.data?.schemeSpecificPart
                appsRepository.refreshInstalledStatus()
                if (pkg != null && intent.action == Intent.ACTION_PACKAGE_REMOVED) {
                    downloadManager.clearState(pkg)
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(
            context,
            packageReceiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )
        onDispose {
            try {
                context.unregisterReceiver(packageReceiver)
            } catch (_: Exception) {}
        }
    }

    // Keep download states synchronized with actual installed status (clears stale Installed states after uninstall)
    LaunchedEffect(apps) {
        apps.forEach { app ->
            val st = downloadStates[app.packageName]
            if (!app.isInstalled && st is DownloadState.Installed) {
                downloadManager.clearState(app.packageName)
            }
        }
    }

    val updatesCount = apps.count { it.hasUpdate }

    // Play Store behaviour: back from any other tab returns to "Apps" before leaving the app
    BackHandler(
        enabled = selectedAppDetail == null && !showDeveloperStudio && !showAdminPanel &&
            currentTab != StoreTab.APPS
    ) {
        currentTab = StoreTab.APPS
    }

    // Intercept back button
    BackHandler(enabled = selectedAppDetail != null || showDeveloperStudio || showAdminPanel) {
        if (showAdminPanel) {
            showAdminPanel = false
        } else if (selectedAppDetail != null) {
            selectedAppDetail = null
        } else if (showDeveloperStudio) {
            showDeveloperStudio = false
        }
    }

    var pendingBetaDownloadApp by remember { mutableStateOf<AppItem?>(null) }

    val handleAppAction: (AppItem) -> Unit = { app ->
        if (app.isInstalled && !app.hasUpdate) {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(app.packageName)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)
            }
        } else if (!app.isCompatible) {
            android.widget.Toast.makeText(
                context,
                "${app.name} needs ${app.minAndroidLabel} or newer",
                android.widget.Toast.LENGTH_LONG
            ).show()
        } else if (app.isBeta && !app.isInstalled) {
            // Ask once before the first Beta install; Beta updates then flow like normal updates.
            pendingBetaDownloadApp = app
        } else {
            downloadManager.startDownload(
                app = app,
                autoInstall = true,
                unattended = settings.unattendedMode
            )
        }
    }

    pendingBetaDownloadApp?.let { betaApp ->
        AlertDialog(
            onDismissRequest = { pendingBetaDownloadApp = null },
            title = {
                Text(
                    text = "Beta Version Warning",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "${betaApp.name} (v${betaApp.latestVersionName}) is a Beta release for testing. It may contain bugs or unfinished features. Do you want to download and install it?"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingBetaDownloadApp = null
                        downloadManager.startDownload(
                            app = betaApp,
                            autoInstall = true,
                            unattended = settings.unattendedMode
                        )
                    }
                ) {
                    Text("Download Beta", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingBetaDownloadApp = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    val accountName = developerProfile?.let { p ->
        p.studioName.ifBlank { p.displayName.ifBlank { "@" + p.username } }
    } ?: "Nox Store user"
    val avatarLetter = accountName.removePrefix("@").take(1).ifBlank { "N" }
    val isOwner = developerProfile?.username.equals(AdminRepository.OWNER_USERNAME, ignoreCase = true)

    if (showAccount) {
        PlayAccountDialog(
            name = accountName,
            subtitle = if (isOwner) "Store Owner (Admin)" else "Official Nox Studios App Store",
            avatarLetter = avatarLetter,
            updatesCount = updatesCount,
            isOwner = isOwner,
            onDismiss = { showAccount = false },
            onManageApps = { showAccount = false; currentTab = StoreTab.UPDATES },
            onDownloads = { showAccount = false; currentTab = StoreTab.DOWNLOADS },
            onSettings = { showAccount = false; currentTab = StoreTab.SETTINGS },
            onDeveloperStudio = { showAccount = false; showDeveloperStudio = true },
            onAdminPanel = { showAccount = false; showAdminPanel = true },
            onAbout = { showAccount = false; currentTab = StoreTab.SETTINGS }
        )
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        containerColor = MaterialTheme.colorScheme.background
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            val navKey = when {
                showAdminPanel -> NavKey(level = 3, name = "admin")
                showDeveloperStudio -> NavKey(level = 2, name = "studio")
                selectedAppDetail != null -> NavKey(
                    level = 1,
                    name = "detail:${selectedAppDetail!!.packageName}",
                    app = selectedAppDetail
                )
                else -> NavKey(level = 0, name = "tab:${currentTab.name}", tab = currentTab)
            }

            AnimatedContent(
                targetState = navKey,
                contentKey = { it.name },
                transitionSpec = {
                    val transform = when {
                        targetState.level > initialState.level ->
                            (slideInHorizontally(tween(280)) { it / 4 } + fadeIn(tween(280))) togetherWith
                                    fadeOut(tween(160))
                        targetState.level < initialState.level ->
                            fadeIn(tween(220)) togetherWith
                                    (slideOutHorizontally(tween(260)) { it / 4 } + fadeOut(tween(220)))
                        else -> fadeIn(tween(220)) togetherWith fadeOut(tween(140))
                    }
                    transform.targetContentZIndex = targetState.level.toFloat()
                    transform
                },
                label = "screenTransition",
                modifier = Modifier.fillMaxSize()
            ) { key ->
                when {
                    key.level == 3 -> {
                        AdminPanelScreen(
                            adminRepository = adminRepository,
                            appsRepository = appsRepository,
                            ownerToken = developerProfile?.token,
                            onBackClick = { showAdminPanel = false }
                        )
                    }

                    key.level == 2 -> {
                        DeveloperStudioScreen(
                            developerRepository = developerRepository,
                            appsRepository = appsRepository,
                            onBackClick = { showDeveloperStudio = false },
                            onOpenAdminPanel = { showAdminPanel = true }
                        )
                    }

                    key.level == 1 && key.app != null -> {
                        val app = key.app
                        val currentAppInList = apps.firstOrNull {
                            it.id == app.id || it.packageName == app.packageName
                        } ?: app
                        val downloadState = downloadStates[currentAppInList.packageName]
                            ?: downloadStates[app.packageName]
                            ?: DownloadState.Idle

                        AppDetailScreen(
                            app = currentAppInList,
                            downloadState = downloadState,
                            onBackClick = { selectedAppDetail = null },
                            onActionClick = { handleAppAction(currentAppInList) },
                            onCancelDownload = { downloadManager.cancelDownload(currentAppInList.packageName) },
                            isWishlisted = currentAppInList.packageName in wishlist,
                            onToggleWishlist = { userPrefsRepository.toggleWishlist(currentAppInList.packageName) }
                        )
                    }

                    key.tab == StoreTab.UPDATES -> {
                        UpdatesScreen(
                            apps = apps,
                            downloadStates = downloadStates,
                            isRefreshing = isRefreshing,
                            onRefresh = {
                                appsRepository.refreshInstalledStatus()
                                appsRepository.fetchRemoteCentralRegistry()
                                appsRepository.syncAllFromGitHub(force = true)
                            },
                            onAppClick = { selectedAppDetail = it },
                            onUpdateApp = handleAppAction,
                            onUpdateAll = {
                                val selfPkg = context.packageName
                                val updates = apps
                                    .filter { it.hasUpdate && it.isCompatible }
                                    .sortedBy { if (it.packageName == selfPkg) 1 else 0 } // update Nox Store itself last
                                updates.forEach { updateApp ->
                                    downloadManager.startDownload(
                                        app = updateApp,
                                        autoInstall = true,
                                        unattended = settings.unattendedMode
                                    )
                                }
                            }
                        )
                    }

                    key.tab == StoreTab.DOWNLOADS -> {
                        DownloadsScreen(
                            apps = apps,
                            downloadStates = downloadStates,
                            onCancelDownload = { downloadManager.cancelDownload(it) },
                            onRetryDownload = { handleAppAction(it) }
                        )
                    }

                    key.tab == StoreTab.SETTINGS -> {
                        SettingsScreen(
                            settings = settings,
                            onSettingsChanged = { settingsRepository.updateSettings(it) },
                            developerProfile = developerProfile,
                            isOwner = isOwner,
                            onOpenAdminPanel = { showAdminPanel = true },
                            onOpenOwnerSignIn = { showDeveloperStudio = true },
                            onSaveDeveloperInfo = { studio, bio, email, website, location ->
                                developerRepository.saveDeveloperInfo(
                                    studioName = studio,
                                    bio = bio,
                                    email = email,
                                    website = website,
                                    location = location
                                )
                            }
                        )
                    }

                    key.tab == StoreTab.SEARCH -> {
                        PlaySearchScreen(
                            apps = apps,
                            downloadStates = downloadStates,
                            onAppClick = { selectedAppDetail = it },
                            onAppAction = handleAppAction,
                            avatarLetter = avatarLetter,
                            onAvatarClick = { showAccount = true },
                            recentSearches = recentSearches,
                            onSearchSubmitted = { userPrefsRepository.addRecentSearch(it) },
                            onRemoveRecent = { userPrefsRepository.removeRecentSearch(it) },
                            onClearRecent = { userPrefsRepository.clearRecentSearches() }
                        )
                    }

                    else -> {
                        PlayBrowseScreen(
                            isGames = key.tab == StoreTab.GAMES,
                            allApps = apps,
                            downloadStates = downloadStates,
                            onAppClick = { selectedAppDetail = it },
                            onAppAction = handleAppAction,
                            onSearchClick = { currentTab = StoreTab.SEARCH },
                            onAvatarClick = { showAccount = true },
                            avatarLetter = avatarLetter,
                            updatesCount = updatesCount,
                            onOpenUpdates = { currentTab = StoreTab.UPDATES },
                            isRefreshing = isRefreshing,
                            onRefresh = {
                                appsRepository.refreshInstalledStatus()
                                appsRepository.fetchRemoteCentralRegistry()
                                appsRepository.syncAllFromGitHub(force = true)
                            },
                            notice = storeNotice
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = selectedAppDetail == null && !showDeveloperStudio && !showAdminPanel,
                enter = slideInVertically(tween(250)) { it } + fadeIn(tween(250)),
                exit = slideOutVertically(tween(200)) { it } + fadeOut(tween(200)),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                StoreBottomNav(
                    currentTab = currentTab,
                    updatesCount = updatesCount,
                    onTabSelected = { currentTab = it }
                )
            }
        }
    }
}

/** Identifies which screen is visible; used to drive the screen transition animation. */
private data class NavKey(
    val level: Int,
    val name: String,
    val tab: StoreTab = StoreTab.APPS,
    val app: AppItem? = null
)

@Composable
fun StoreBottomNav(
    currentTab: StoreTab,
    updatesCount: Int,
    onTabSelected: (StoreTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    // Google Play style flat Material 3 navigation bar
    NavigationBar(
        modifier = modifier,
        containerColor = colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
        windowInsets = WindowInsets(0, 0, 0, 0)
    ) {
        StoreTab.entries.filter { it.inBottomBar }.forEach { tab ->
            val selected = tab == currentTab ||
                (tab == StoreTab.UPDATES && (currentTab == StoreTab.DOWNLOADS))
            NavigationBarItem(
                selected = selected,
                onClick = { onTabSelected(tab) },
                icon = {
                    BadgedBox(
                        badge = {
                            if (tab == StoreTab.UPDATES && updatesCount > 0) {
                                Badge(
                                    containerColor = colorScheme.error,
                                    contentColor = colorScheme.onError
                                ) {
                                    Text(
                                        text = if (updatesCount > 99) "99+" else "$updatesCount",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    ) {
                        Icon(imageVector = tab.icon, contentDescription = tab.label)
                    }
                },
                label = {
                    Text(
                        text = tab.label,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = colorScheme.onSecondaryContainer,
                    selectedTextColor = colorScheme.onSurface,
                    indicatorColor = colorScheme.secondaryContainer,
                    unselectedIconColor = colorScheme.onSurfaceVariant,
                    unselectedTextColor = colorScheme.onSurfaceVariant
                )
            )
        }
    }
}
