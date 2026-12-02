package com.nox.store

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.nox.store.ui.screens.MainScaffold
import com.nox.store.ui.screens.SplashScreen
import com.nox.store.ui.theme.NoxStoreTheme
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    private val requestNotificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            // Notification permission callback
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Check and ask for notification permission on Android 13+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        val app = NoxStoreApp.instance
        val deepLinkPackage = intent?.data?.let { uri ->
            val segs = uri.pathSegments
            val idx = segs.indexOf("app")
            if (idx >= 0 && idx + 1 < segs.size) segs[idx + 1] else null
        }

        setContent {
            val settings by app.settingsRepository.settings.collectAsState()
            var showSplash by remember { mutableStateOf(true) }

            LaunchedEffect(Unit) {
                delay(1600L)
                showSplash = false
            }

            NoxStoreTheme(
                themeMode = settings.themeMode,
                dynamicColor = settings.dynamicColors
            ) {
                Crossfade(
                    targetState = showSplash,
                    animationSpec = tween(350),
                    label = "splashTransition"
                ) { isSplash ->
                    if (isSplash) {
                        SplashScreen()
                    } else {
                        MainScaffold(
                            appsRepository = app.appsRepository,
                            downloadManager = app.downloadManager,
                            settingsRepository = app.settingsRepository,
                            developerRepository = app.developerRepository,
                            adminRepository = app.adminRepository,
                            userPrefsRepository = app.userPrefsRepository,
                            initialPackageName = deepLinkPackage
                        )
                    }
                }
            }
        }
    }
}
