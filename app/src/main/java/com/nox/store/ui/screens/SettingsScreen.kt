package com.nox.store.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nox.store.R
import com.nox.store.data.model.AppThemeMode
import com.nox.store.data.model.DeveloperProfile
import com.nox.store.data.model.StoreSettings
import com.nox.store.NoxStoreApp
import com.nox.store.data.model.AppItem
import com.nox.store.data.repository.DevLog
import com.nox.store.data.repository.InstallerManager
import com.nox.store.data.repository.ReleaseTracker
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.text.font.FontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.nox.store.ui.components.AppIcon
import com.nox.store.ui.components.ScreenHeader
import com.nox.store.ui.theme.NoxAccentPink
import com.nox.store.ui.theme.NoxInstallGreen
import com.nox.store.ui.theme.NoxUpdateBlue
import com.nox.store.ui.theme.NoxWarning
import com.nox.store.worker.AutoUpdateWorker

private enum class SettingsPage {
    MAIN,
    APPEARANCE,
    AUTO_UPDATE,
    DEVELOPER,
    DEV_OPTIONS,
    ABOUT
}

@Composable
fun SettingsScreen(
    settings: StoreSettings,
    onSettingsChanged: (StoreSettings) -> Unit,
    modifier: Modifier = Modifier,
    developerProfile: DeveloperProfile? = null,
    isOwner: Boolean = false,
    onOpenAdminPanel: () -> Unit = {},
    onOpenOwnerSignIn: () -> Unit = {},
    onSaveDeveloperInfo: (studioName: String, bio: String, email: String, website: String, location: String) -> Unit = { _, _, _, _, _ -> }
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colorScheme = MaterialTheme.colorScheme

    var currentPage by remember { mutableStateOf(SettingsPage.MAIN) }
    var canInstall by remember { mutableStateOf(InstallerManager.canInstallPackages(context)) }

    BackHandler(enabled = currentPage != SettingsPage.MAIN) {
        currentPage = SettingsPage.MAIN
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canInstall = InstallerManager.canInstallPackages(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val versionName = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0"
        } catch (_: Exception) {
            "1.0"
        }
    }

    // Saves settings and re-schedules the background worker immediately when
    // anything that affects it changes (previously this only applied after a restart).
    val updateSettings: (StoreSettings) -> Unit = { newSettings ->
        onSettingsChanged(newSettings)
        val workerChanged = newSettings.autoUpdateEnabled != settings.autoUpdateEnabled ||
                newSettings.wifiOnly != settings.wifiOnly ||
                newSettings.autoUpdateIntervalHours != settings.autoUpdateIntervalHours
        if (workerChanged) {
            if (newSettings.autoUpdateEnabled) {
                AutoUpdateWorker.schedule(
                    context = context,
                    intervalHours = newSettings.autoUpdateIntervalHours,
                    wifiOnly = newSettings.wifiOnly,
                    replaceExisting = true
                )
            } else {
                AutoUpdateWorker.cancel(context)
            }
        }
    }

    AnimatedContent(
        targetState = currentPage,
        transitionSpec = {
            if (targetState != SettingsPage.MAIN) {
                (slideInHorizontally(tween(240)) { it / 4 } + fadeIn(tween(240))) togetherWith
                        fadeOut(tween(150))
            } else {
                fadeIn(tween(200)) togetherWith
                        (slideOutHorizontally(tween(220)) { it / 4 } + fadeOut(tween(200)))
            }
        },
        label = "settingsPageTransition",
        modifier = modifier
            .fillMaxSize()
            .background(colorScheme.background)
    ) { page ->
        when (page) {
            SettingsPage.MAIN -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    ScreenHeader(
                        title = stringResource(R.string.settings_title),
                        subtitle = stringResource(R.string.settings_sub)
                    )

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 8.dp, bottom = 100.dp)
                    ) {
                        item {
                            SettingsGroupTitle(stringResource(R.string.settings_permissions))
                            SettingsCard {
                                SettingsNavRow(
                                    icon = if (canInstall) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                                    iconTint = if (canInstall) NoxInstallGreen else NoxWarning,
                                    title = if (canInstall) stringResource(R.string.settings_perm_ok) else stringResource(R.string.settings_perm_needed),
                                    subtitle = if (canInstall) stringResource(R.string.settings_perm_ok_sub) else stringResource(R.string.settings_perm_needed_sub),
                                    onClick = { InstallerManager.openInstallPermissionSettings(context) }
                                )
                            }
                        }

                        item {
                            Spacer(modifier = Modifier.height(14.dp))
                            SettingsCard {
                                SettingsNavRow(
                                    icon = Icons.Rounded.Palette,
                                    iconTint = colorScheme.primary,
                                    title = stringResource(R.string.settings_appearance),
                                    subtitle = "${stringResource(R.string.settings_theme)} • ${stringResource(R.string.settings_language)}",
                                    onClick = { currentPage = SettingsPage.APPEARANCE }
                                )
                                CardDivider()
                                SettingsNavRow(
                                    icon = Icons.Rounded.Sync,
                                    iconTint = NoxUpdateBlue,
                                    title = stringResource(R.string.settings_auto_update_group),
                                    subtitle = if (settings.autoUpdateEnabled) {
                                        "${settings.autoUpdateIntervalHours}h • " +
                                            if (settings.wifiOnly) stringResource(R.string.settings_wifi) else stringResource(R.string.settings_auto_update)
                                    } else {
                                        stringResource(R.string.settings_auto_update_sub)
                                    },
                                    onClick = { currentPage = SettingsPage.AUTO_UPDATE }
                                )
                                if (developerProfile != null) {
                                    CardDivider()
                                    val devTitle = developerProfile.studioName.ifBlank {
                                        developerProfile.displayName.ifBlank { "@${developerProfile.username}" }
                                    }
                                    SettingsNavRow(
                                        icon = Icons.Rounded.Code,
                                        iconTint = NoxInstallGreen,
                                        title = "Developer",
                                        subtitle = "$devTitle • Profile & Support Info",
                                        onClick = { currentPage = SettingsPage.DEVELOPER }
                                    )
                                }
                                CardDivider()
                                SettingsNavRow(
                                    icon = Icons.Rounded.Build,
                                    iconTint = NoxWarning,
                                    title = "Developer options",
                                    subtitle = "Update engine, diagnostics, logs & cache",
                                    onClick = { currentPage = SettingsPage.DEV_OPTIONS }
                                )
                                CardDivider()
                                SettingsNavRow(
                                    icon = Icons.Rounded.Info,
                                    iconTint = NoxAccentPink,
                                    title = stringResource(R.string.settings_about),
                                    subtitle = "Nox Store • ${stringResource(R.string.settings_version, versionName)}",
                                    onClick = { currentPage = SettingsPage.ABOUT }
                                )
                            }
                        }
                    }
                }
            }

            SettingsPage.APPEARANCE -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    SettingsSubHeader(
                        title = stringResource(R.string.settings_appearance),
                        onBackClick = { currentPage = SettingsPage.MAIN }
                    )

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 8.dp, bottom = 100.dp)
                    ) {
                        item {
                            SettingsCard {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text(
                                        text = stringResource(R.string.settings_theme),
                                        style = MaterialTheme.typography.titleMedium.copy(color = colorScheme.onSurface)
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        AppThemeMode.entries.forEach { mode ->
                                            ThemePreviewTile(
                                                mode = mode,
                                                selected = settings.themeMode == mode,
                                                onClick = { updateSettings(settings.copy(themeMode = mode)) },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    CardDivider()
                                    SettingsNavRow(
                                        icon = Icons.Rounded.Translate,
                                        iconTint = NoxUpdateBlue,
                                        title = stringResource(R.string.settings_language),
                                        subtitle = stringResource(R.string.settings_language_sub),
                                        onClick = {
                                            try {
                                                val intent = Intent(Settings.ACTION_APP_LOCALE_SETTINGS)
                                                    .setData(Uri.fromParts("package", context.packageName, null))
                                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                context.startActivity(intent)
                                            } catch (_: Exception) {
                                                context.startActivity(
                                                    Intent(Settings.ACTION_LOCALE_SETTINGS)
                                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                )
                                            }
                                        }
                                    )
                                }
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    CardDivider()
                                    SettingSwitchRow(
                                        icon = Icons.Rounded.AutoAwesome,
                                        iconTint = NoxAccentPink,
                                        title = stringResource(R.string.settings_wallpaper),
                                        subtitle = stringResource(R.string.settings_wallpaper_sub),
                                        checked = settings.dynamicColors,
                                        onCheckedChange = { updateSettings(settings.copy(dynamicColors = it)) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            SettingsPage.AUTO_UPDATE -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    SettingsSubHeader(
                        title = stringResource(R.string.settings_auto_update_group),
                        onBackClick = { currentPage = SettingsPage.MAIN }
                    )

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 8.dp, bottom = 100.dp)
                    ) {
                        item {
                            SettingsCard {
                                SettingSwitchRow(
                                    icon = Icons.Rounded.Sync,
                                    iconTint = colorScheme.primary,
                                    title = stringResource(R.string.settings_auto_update),
                                    subtitle = stringResource(R.string.settings_auto_update_sub),
                                    checked = settings.autoUpdateEnabled,
                                    onCheckedChange = { updateSettings(settings.copy(autoUpdateEnabled = it)) }
                                )
                                CardDivider()
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconBadge(icon = Icons.Rounded.Schedule, tint = NoxUpdateBlue)
                                        Spacer(modifier = Modifier.width(14.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stringResource(R.string.settings_interval),
                                                style = MaterialTheme.typography.titleMedium.copy(color = colorScheme.onSurface)
                                            )
                                            Text(
                                                text = stringResource(R.string.settings_interval_sub),
                                                fontSize = 12.sp,
                                                color = colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(12.dp))
                                    SegmentedPicker(
                                        options = listOf(6L to "6h", 12L to "12h", 24L to "24h"),
                                        selected = settings.autoUpdateIntervalHours,
                                        enabled = settings.autoUpdateEnabled,
                                        onSelect = { hours -> updateSettings(settings.copy(autoUpdateIntervalHours = hours)) }
                                    )
                                }
                                CardDivider()
                                SettingSwitchRow(
                                    icon = Icons.Rounded.SystemUpdate,
                                    iconTint = colorScheme.primary,
                                    title = stringResource(R.string.settings_silent),
                                    subtitle = stringResource(R.string.settings_silent_sub),
                                    checked = settings.unattendedMode,
                                    onCheckedChange = { updateSettings(settings.copy(unattendedMode = it)) }
                                )
                                CardDivider()
                                SettingSwitchRow(
                                    icon = Icons.Rounded.Science,
                                    iconTint = NoxWarning,
                                    title = "Auto-update Beta apps",
                                    subtitle = "Also install new Beta releases automatically",
                                    checked = settings.autoUpdateBeta,
                                    onCheckedChange = { updateSettings(settings.copy(autoUpdateBeta = it)) }
                                )
                                CardDivider()
                                SettingSwitchRow(
                                    icon = Icons.Rounded.Wifi,
                                    iconTint = NoxUpdateBlue,
                                    title = stringResource(R.string.settings_wifi),
                                    subtitle = stringResource(R.string.settings_wifi_sub),
                                    checked = settings.wifiOnly,
                                    onCheckedChange = { updateSettings(settings.copy(wifiOnly = it)) }
                                )
                                CardDivider()
                                SettingSwitchRow(
                                    icon = Icons.Rounded.Notifications,
                                    iconTint = NoxWarning,
                                    title = stringResource(R.string.settings_notifications),
                                    subtitle = stringResource(R.string.settings_notifications_sub),
                                    checked = settings.notifyOnUpdate,
                                    onCheckedChange = { updateSettings(settings.copy(notifyOnUpdate = it)) }
                                )
                            }
                        }

                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(colorScheme.primary.copy(alpha = 0.08f))
                                    .padding(14.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Security,
                                    contentDescription = null,
                                    tint = colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                        "Your phone (${AppItem.androidVersionLabel(Build.VERSION.SDK_INT)}) supports silent updates. Apps installed through Nox Store update automatically in the background. Apps first installed from somewhere else need one tap the first time. If Play Protect blocks an install, turn off \"Scan apps with Play Protect\" in the Play Store settings."
                                    } else {
                                        "Your phone (${AppItem.androidVersionLabel(Build.VERSION.SDK_INT)}) does not allow silent installs. Updates are downloaded automatically in the background and you get a \"Tap to install\" notification."
                                    },
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                    color = colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            SettingsPage.DEV_OPTIONS -> {
                DeveloperOptionsPage(
                    settings = settings,
                    onSettingsChanged = updateSettings,
                    isOwner = isOwner,
                    onOpenAdminPanel = onOpenAdminPanel,
                    onOpenOwnerSignIn = onOpenOwnerSignIn,
                    onBack = { currentPage = SettingsPage.MAIN }
                )
            }

            SettingsPage.DEVELOPER -> {
                val dev = developerProfile
                if (dev == null) {
                    currentPage = SettingsPage.MAIN
                } else {
                    var studioInput by remember(dev.studioName, dev.displayName) {
                        mutableStateOf(dev.studioName.ifBlank { dev.displayName })
                    }
                    var bioInput by remember(dev.bio) { mutableStateOf(dev.bio) }
                    var emailInput by remember(dev.email) { mutableStateOf(dev.email) }
                    var websiteInput by remember(dev.website) { mutableStateOf(dev.website) }
                    var locationInput by remember(dev.location) { mutableStateOf(dev.location) }
                    var savedBanner by remember { mutableStateOf(false) }

                    Column(modifier = Modifier.fillMaxSize()) {
                        SettingsSubHeader(
                            title = "Developer",
                            onBackClick = { currentPage = SettingsPage.MAIN }
                        )

                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(top = 8.dp, bottom = 100.dp)
                        ) {
                            item {
                                SettingsCard {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Text(
                                            text = "Signed in as @${dev.username}",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colorScheme.primary
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))

                                        Text("Developer / Studio Name", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colorScheme.onSurfaceVariant)
                                        Spacer(modifier = Modifier.height(6.dp))
                                        BasicInputBox(
                                            value = studioInput,
                                            onValueChange = { studioInput = it; savedBanner = false },
                                            placeholder = "e.g., Nox Studios"
                                        )

                                        Spacer(modifier = Modifier.height(12.dp))
                                        Text("Developer Bio", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colorScheme.onSurfaceVariant)
                                        Spacer(modifier = Modifier.height(6.dp))
                                        BasicInputBox(
                                            value = bioInput,
                                            onValueChange = { bioInput = it; savedBanner = false },
                                            placeholder = "Short description about your studio or apps",
                                            singleLine = false
                                        )

                                        Spacer(modifier = Modifier.height(12.dp))
                                        Text("Support Email", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colorScheme.onSurfaceVariant)
                                        Spacer(modifier = Modifier.height(6.dp))
                                        BasicInputBox(
                                            value = emailInput,
                                            onValueChange = { emailInput = it; savedBanner = false },
                                            placeholder = "support@example.com"
                                        )

                                        Spacer(modifier = Modifier.height(12.dp))
                                        Text("Website URL", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colorScheme.onSurfaceVariant)
                                        Spacer(modifier = Modifier.height(6.dp))
                                        BasicInputBox(
                                            value = websiteInput,
                                            onValueChange = { websiteInput = it; savedBanner = false },
                                            placeholder = "https://yourwebsite.com"
                                        )

                                        Spacer(modifier = Modifier.height(12.dp))
                                        Text("Location / Address", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colorScheme.onSurfaceVariant)
                                        Spacer(modifier = Modifier.height(6.dp))
                                        BasicInputBox(
                                            value = locationInput,
                                            onValueChange = { locationInput = it; savedBanner = false },
                                            placeholder = "e.g., Dhaka, Bangladesh"
                                        )

                                        if (savedBanner) {
                                            Spacer(modifier = Modifier.height(12.dp))
                                            Text(
                                                text = "Developer profile saved!",
                                                color = NoxInstallGreen,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }

                                        Spacer(modifier = Modifier.height(16.dp))
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(46.dp)
                                                .clip(RoundedCornerShape(23.dp))
                                                .background(NoxInstallGreen)
                                                .clickable {
                                                    onSaveDeveloperInfo(
                                                        studioInput,
                                                        bioInput,
                                                        emailInput,
                                                        websiteInput,
                                                        locationInput
                                                    )
                                                    savedBanner = true
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "Save Developer Profile",
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            SettingsPage.ABOUT -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    SettingsSubHeader(
                        title = stringResource(R.string.settings_about),
                        onBackClick = { currentPage = SettingsPage.MAIN }
                    )

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 8.dp, bottom = 100.dp)
                    ) {
                        item {
                            SettingsCard {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AppIcon(
                                        iconUrl = "",
                                        appName = "Nox Store",
                                        sizeDp = 52,
                                        packageName = context.packageName
                                    )
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Nox Store",
                                            style = MaterialTheme.typography.titleMedium.copy(color = colorScheme.onSurface)
                                        )
                                        Text(
                                            text = stringResource(R.string.settings_version, versionName),
                                            fontSize = 12.sp,
                                            color = colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.Info,
                                        contentDescription = null,
                                        tint = colorScheme.onSurfaceVariant
                                    )
                                }
                                CardDivider()
                                Text(
                                    text = "Package com.nox.store • Target SDK 35 (Android 15)\nApp distribution with silent background updates.",
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp,
                                    color = colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSubHeader(
    title: String,
    onBackClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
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
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Bold,
                color = colorScheme.onSurface
            )
        )
    }
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(icon = icon, tint = iconTint)
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(color = colorScheme.onSurface)
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SettingsGroupTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge.copy(
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold
        ),
        modifier = Modifier.padding(start = 24.dp, end = 20.dp, top = 18.dp, bottom = 8.dp)
    )
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer),
        content = content
    )
}

@Composable
private fun CardDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 68.dp),
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
        thickness = 0.5.dp
    )
}

@Composable
private fun IconBadge(icon: ImageVector, tint: Color) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun ThemePreviewTile(
    mode: AppThemeMode,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val (bg, card, line) = when (mode) {
        AppThemeMode.SYSTEM -> Triple(Color(0xFF6B6F86), Color(0xFFB9BCCD), Color(0xFFFFFFFF))
        AppThemeMode.LIGHT -> Triple(Color(0xFFF7F8FC), Color(0xFFFFFFFF), Color(0xFFDDE0EC))
        AppThemeMode.DARK -> Triple(Color(0xFF11131D), Color(0xFF1F2333), Color(0xFF3A3F58))
        AppThemeMode.AMOLED -> Triple(Color(0xFF000000), Color(0xFF111116), Color(0xFF2A2A36))
    }
    val borderColor by animateColorAsState(
        targetValue = if (selected) colorScheme.primary else colorScheme.outline,
        animationSpec = tween(200),
        label = "themeTileBorder"
    )

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(bg)
                .border(if (selected) 2.dp else 1.dp, borderColor, RoundedCornerShape(14.dp))
                .padding(8.dp)
        ) {
            // Tiny mock UI
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(card)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(colorScheme.primary)
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(line)
                    )
                }
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = colorScheme.onPrimary,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = mode.label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) colorScheme.primary else colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun <T> SegmentedPicker(
    options: List<Pair<T, String>>,
    selected: T,
    enabled: Boolean,
    onSelect: (T) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colorScheme.surfaceContainerHigh)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            val bg by animateColorAsState(
                targetValue = if (isSelected) colorScheme.primary else Color.Transparent,
                animationSpec = tween(200),
                label = "segmentBg"
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(bg)
                    .clickable(enabled = enabled) { onSelect(value) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = when {
                        !enabled -> colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        isSelected -> colorScheme.onPrimary
                        else -> colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(icon = icon, tint = iconTint)
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(color = colorScheme.onSurface)
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = colorScheme.primary,
                checkedBorderColor = Color.Transparent,
                uncheckedThumbColor = colorScheme.onSurfaceVariant,
                uncheckedTrackColor = colorScheme.surfaceContainerHigh,
                uncheckedBorderColor = colorScheme.outline
            )
        )
    }
}


// ---------------------------------------------------------------------------------------------
// Developer options
// ---------------------------------------------------------------------------------------------

private fun installerOf(context: android.content.Context, pkg: String): String {
    return try {
        val pm = context.packageManager
        val installer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            pm.getInstallSourceInfo(pkg).installingPackageName
        } else {
            @Suppress("DEPRECATION")
            pm.getInstallerPackageName(pkg)
        }
        when (installer) {
            null -> "Unknown / file"
            context.packageName -> "Nox Store ✓"
            "com.android.vending" -> "Play Store"
            "com.google.android.packageinstaller", "com.android.packageinstaller" -> "Package installer"
            else -> installer
        }
    } catch (_: Exception) {
        "Unknown"
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> "${bytes / 1024} KB"
    else -> "$bytes B"
}

@Composable
private fun DeveloperOptionsPage(
    settings: StoreSettings,
    onSettingsChanged: (StoreSettings) -> Unit,
    isOwner: Boolean = false,
    onOpenAdminPanel: () -> Unit = {},
    onOpenOwnerSignIn: () -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = MaterialTheme.colorScheme
    val app = NoxStoreApp.instance
    val apps by app.appsRepository.apps.collectAsState()

    var refreshTick by remember { mutableStateOf(0) }
    var toast by remember { mutableStateOf<String?>(null) }

    val cacheSize = remember(refreshTick) { app.downloadManager.apkCacheSize() }
    val tracked = remember(refreshTick) { ReleaseTracker.entryCount(context) }
    val lastCheck = remember(refreshTick) { DevLog.lastAutoCheck(context) }
    val logLines = remember(refreshTick) { DevLog.lines(context) }
    val sdk = Build.VERSION.SDK_INT
    val silent = sdk >= Build.VERSION_CODES.S

    Column(modifier = Modifier.fillMaxSize()) {
        SettingsSubHeader(title = "Developer options", onBackClick = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 8.dp, bottom = 100.dp)
        ) {
            // ---- Device & engine status
            item {
                SettingsGroupTitle("Device & update engine")
                SettingsCard {
                    val lastText = if (lastCheck.first > 0L) {
                        SimpleDateFormat("dd MMM, HH:mm", Locale.US).format(Date(lastCheck.first)) +
                            " • " + lastCheck.second
                    } else {
                        "Never"
                    }
                    DevInfoRow(Icons.Rounded.PhoneAndroid, "Android", "${AppItem.androidVersionLabel(sdk)} (API $sdk) • ${Build.MANUFACTURER} ${Build.MODEL}")
                    CardDivider()
                    DevInfoRow(
                        Icons.Rounded.SystemUpdate, "Silent install",
                        if (silent) "Supported (Android 12+)" else "Not supported — tap-to-install notifications"
                    )
                    CardDivider()
                    DevInfoRow(
                        Icons.Rounded.Security, "Install permission",
                        if (InstallerManager.canInstallPackages(context)) "Granted" else "Missing — updates can't install"
                    )
                    CardDivider()
                    DevInfoRow(Icons.Rounded.History, "Last auto-check", lastText)
                    CardDivider()
                    DevInfoRow(Icons.Rounded.Terminal, "Tracked releases", "$tracked APK(s) with verified versionCode • cache ${formatBytes(cacheSize)}")
                }
            }

            // ---- Actions
            item {
                Spacer(modifier = Modifier.height(14.dp))
                SettingsGroupTitle("Actions")
                SettingsCard {
                    SettingsNavRow(
                        icon = Icons.Rounded.Code,
                        iconTint = NoxAccentPink,
                        title = if (isOwner) "Admin Panel (Owner)" else "Owner / Admin Sign In",
                        subtitle = if (isOwner) "Build AAB, Approvals, Reports & Moderation" else "Sign in with @shahin0964 to access Admin Panel",
                        onClick = { if (isOwner) onOpenAdminPanel() else onOpenOwnerSignIn() }
                    )
                    CardDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.Refresh,
                        iconTint = NoxUpdateBlue,
                        title = "Run update check now",
                        subtitle = "Checks every app and installs available updates",
                        onClick = {
                            AutoUpdateWorker.runNow(context)
                            toast = "Update check started — see the log below"
                            refreshTick++
                        }
                    )
                    CardDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.Sync,
                        iconTint = colorScheme.primary,
                        title = "Refresh catalog",
                        subtitle = "Re-download apps.json and GitHub releases",
                        onClick = {
                            app.appsRepository.fetchRemoteCentralRegistry()
                            app.appsRepository.syncAllFromGitHub()
                            toast = "Catalog refresh started"
                        }
                    )
                    CardDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.Delete,
                        iconTint = NoxWarning,
                        title = "Clear APK cache",
                        subtitle = "Delete downloaded APK files (${formatBytes(cacheSize)})",
                        onClick = {
                            val freed = app.downloadManager.clearApkCache()
                            toast = "Freed ${formatBytes(freed)}"
                            refreshTick++
                        }
                    )
                    CardDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.BugReport,
                        iconTint = NoxAccentPink,
                        title = "Reset update detection",
                        subtitle = "Forget verified versionCodes & failed-install back-off",
                        onClick = {
                            ReleaseTracker.reset(context)
                            app.appsRepository.refreshInstalledStatus()
                            DevLog.log(context, "DevOptions", "Update detection reset")
                            toast = "Update detection reset"
                            refreshTick++
                        }
                    )
                }
                toast?.let {
                    Text(
                        text = it,
                        fontSize = 12.sp,
                        color = NoxInstallGreen,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                    )
                }
            }

            // ---- Toggles
            item {
                Spacer(modifier = Modifier.height(14.dp))
                SettingsGroupTitle("Behaviour")
                SettingsCard {
                    SettingSwitchRow(
                        icon = Icons.Rounded.Science,
                        iconTint = NoxWarning,
                        title = "Auto-update Beta apps",
                        subtitle = "Include Beta-track releases in background updates",
                        checked = settings.autoUpdateBeta,
                        onCheckedChange = { onSettingsChanged(settings.copy(autoUpdateBeta = it)) }
                    )
                    CardDivider()
                    SettingSwitchRow(
                        icon = Icons.Rounded.Code,
                        iconTint = NoxUpdateBlue,
                        title = "Show technical details",
                        subtitle = "Package, real versionCode and installer on app pages",
                        checked = settings.developerMode,
                        onCheckedChange = { onSettingsChanged(settings.copy(developerMode = it)) }
                    )
                }
            }

            // ---- Installed apps diagnostics
            val installed = apps.filter { it.isInstalled }
            if (installed.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(14.dp))
                    SettingsGroupTitle("Installed apps (${installed.size})")
                    SettingsCard {
                        installed.forEachIndexed { index, item ->
                            if (index > 0) CardDivider()
                            val real = item.resolvedApkVersionCode?.toString() ?: "not verified yet"
                            val status = when {
                                !item.isCompatible -> "⚠ needs ${item.minAndroidLabel}"
                                item.hasUpdate -> "Update → ${item.latestVersionName}"
                                else -> "Up to date"
                            }
                            DevInfoRow(
                                icon = if (item.hasUpdate) Icons.Rounded.SystemUpdate else Icons.Rounded.CheckCircle,
                                title = item.name + if (item.isBeta) "  • BETA" else "",
                                value = "${item.packageName}\n" +
                                    "Installed ${item.installedVersionName} (${item.installedVersionCode}) • release APK code: $real\n" +
                                    "Installer: ${installerOf(context, item.packageName)} • $status" +
                                    if (ReleaseTracker.failureCount(context, item) > 0) {
                                        " • failed ${ReleaseTracker.failureCount(context, item)}x"
                                    } else "",
                                mono = true
                            )
                        }
                    }
                }
            }

            // ---- Event log
            item {
                Spacer(modifier = Modifier.height(14.dp))
                SettingsGroupTitle("Event log")
                SettingsCard {
                    if (logLines.isEmpty()) {
                        Text(
                            text = "No events yet.",
                            fontSize = 12.sp,
                            color = colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    } else {
                        Text(
                            text = logLines.take(40).joinToString("\n"),
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            fontFamily = FontFamily.Monospace,
                            color = colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                    CardDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.Refresh,
                        iconTint = NoxUpdateBlue,
                        title = "Reload log",
                        subtitle = "Show the newest events",
                        onClick = { refreshTick++ }
                    )
                    CardDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.Delete,
                        iconTint = NoxWarning,
                        title = "Clear log",
                        subtitle = "Remove all events",
                        onClick = {
                            DevLog.clear(context)
                            refreshTick++
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun DevInfoRow(icon: ImageVector, title: String, value: String, mono: Boolean = false) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top
    ) {
        IconBadge(icon = icon, tint = colorScheme.primary)
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(color = colorScheme.onSurface)
            )
            Text(
                text = value,
                fontSize = if (mono) 11.sp else 12.sp,
                lineHeight = 16.sp,
                fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
                color = colorScheme.onSurfaceVariant
            )
        }
    }
}
