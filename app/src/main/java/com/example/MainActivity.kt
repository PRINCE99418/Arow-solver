package com.example

import android.Manifest
import android.app.Activity
import android.content.Context
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.capture.GuideForegroundService
import com.example.ui.MainViewModel
import com.example.ui.PermissionHelpers
import com.example.ui.screens.CalibrationScreen
import com.example.ui.screens.DebugViewScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MiuiGuideScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.strings.stringsFor
import com.example.ui.theme.ArrowGuideTheme

private object Routes {
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val CALIBRATION = "calibration"
    const val DEBUG = "debug"
    const val SETTINGS = "settings"
    const val MIUI_GUIDE = "miui_guide"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ArrowGuideRoot()
        }
    }
}

@Composable
private fun ArrowGuideRoot(
    viewModel: MainViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val speedrunStats by viewModel.speedrunStats.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val session by viewModel.sessionState.collectAsStateWithLifecycle()
    val calibration by viewModel.calibration.collectAsStateWithLifecycle()

    val copy = stringsFor(settings.language)
    val navController = rememberNavController()

    // Refresh overlay & notification permission badges whenever user returns from System Settings.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissions()
    }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            val startIntent = GuideForegroundService.createStartIntent(
                context = context,
                resultCode = result.resultCode,
                data = data
            )
            ContextCompat.startForegroundService(context, startIntent)
        } else {
            Toast.makeText(context, copy.toastCaptureDenied, Toast.LENGTH_SHORT).show()
        }
    }

    fun requestStartOrStopGuide() {
        if (session.isServiceRunning) {
            context.startService(GuideForegroundService.createStopIntent(context))
            return
        }
        if (!PermissionHelpers.hasOverlayPermission(context)) {
            Toast.makeText(context, copy.toastNeedOverlay, Toast.LENGTH_SHORT).show()
            PermissionHelpers.openOverlayPermissionSettings(context)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !PermissionHelpers.hasNotificationPermission(context)
        ) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val projectionManager =
            context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        mediaProjectionLauncher.launch(projectionManager.createScreenCaptureIntent())
    }

    ArrowGuideTheme(darkTheme = settings.darkTheme) {
        val startDestination = if (settings.hasCompletedOnboarding) Routes.HOME else Routes.ONBOARDING

        NavHost(
            navController = navController,
            startDestination = startDestination
        ) {
            composable(Routes.ONBOARDING) {
                OnboardingScreen(
                    copy = copy,
                    language = settings.language,
                    onToggleLanguage = viewModel::toggleLanguageQuick,
                    onContinue = {
                        viewModel.completeOnboarding()
                        navController.navigate(Routes.HOME) {
                            popUpTo(Routes.ONBOARDING) { inclusive = true }
                        }
                    },
                    isDark = settings.darkTheme,
                    accentColor = Color(settings.activeHighlightColorInt)
                )
            }

            composable(Routes.HOME) {
                HomeScreen(
                    copy = copy,
                    settings = settings,
                    speedrunStats = speedrunStats,
                    permissions = permissions,
                    session = session,
                    onToggleLanguage = viewModel::toggleLanguageQuick,
                    onStartOrStopGuide = ::requestStartOrStopGuide,
                    onOpenGame = {
                        val launched = PermissionHelpers.launchTargetGame(context)
                        if (!launched) {
                            Toast.makeText(context, copy.gameNotInstalled, Toast.LENGTH_SHORT).show()
                        }
                    },
                    onResetSpeedrunStats = viewModel::resetSpeedrunStats,
                    onGrantOverlay = { PermissionHelpers.openOverlayPermissionSettings(context) },
                    onGrantNotification = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            PermissionHelpers.openAppDetailsSettings(context)
                        }
                    },
                    onGrantAutoTap = { PermissionHelpers.openAccessibilitySettings(context) },
                    onOpenCalibration = { navController.navigate(Routes.CALIBRATION) },
                    onOpenDebug = { navController.navigate(Routes.DEBUG) },
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                    onOpenMiuiGuide = { navController.navigate(Routes.MIUI_GUIDE) }
                )
            }

            composable(Routes.CALIBRATION) {
                CalibrationScreen(
                    copy = copy,
                    calibration = calibration,
                    session = session,
                    onSave = { profile, done -> viewModel.saveCalibrationAndRetest(profile, done) },
                    onReset = { done -> viewModel.resetCalibration(done) },
                    onBack = { navController.popBackStack() },
                    isDark = settings.darkTheme,
                    accentColor = Color(settings.activeHighlightColorInt)
                )
            }

            composable(Routes.DEBUG) {
                DebugViewScreen(
                    copy = copy,
                    session = session,
                    onBack = { navController.popBackStack() },
                    isDark = settings.darkTheme,
                    accentColor = Color(settings.activeHighlightColorInt)
                )
            }

            composable(Routes.SETTINGS) {
                SettingsScreen(
                    copy = copy,
                    settings = settings,
                    onLanguageChange = viewModel::setLanguage,
                    onDefaultModeChange = viewModel::setDefaultHighlightMode,
                    onColorPresetChange = viewModel::setHighlightColor,
                    onCustomColorChange = viewModel::setCustomHighlightColor,
                    onGlowChange = viewModel::setGlowIntensity,
                    onScanIntervalChange = viewModel::setScanIntervalMs,
                    onAutoTapDelayChange = viewModel::setAutoTapDelayMs,
                    onShowStepNumbersChange = viewModel::setShowStepNumbers,
                    onShowBlockedOutlinesChange = viewModel::setShowBlockedOutlines,
                    onShowExitPathsChange = viewModel::setShowExitPaths,
                    onShakeToStopChange = viewModel::setShakeToStopEnabled,
                    onHapticFeedbackChange = viewModel::setHapticFeedbackEnabled,
                    onStealthMiniOrbChange = viewModel::setStealthMiniOrbEnabled,
                    onDarkThemeChange = viewModel::setDarkTheme,
                    onOverlayOffsetChange = viewModel::setOverlayOffset,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.MIUI_GUIDE) {
                MiuiGuideScreen(
                    copy = copy,
                    onOpenAutostart = { PermissionHelpers.openMiuiAutostart(context) },
                    onOpenPopupPerms = { PermissionHelpers.openMiuiOtherPermissions(context) },
                    onOpenBattery = { PermissionHelpers.openBatteryOptimizationSettings(context) },
                    onBack = { navController.popBackStack() },
                    isDark = settings.darkTheme,
                    accentColor = Color(settings.activeHighlightColorInt)
                )
            }
        }
    }
}
