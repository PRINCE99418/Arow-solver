package com.example.ui

import android.app.Application
import android.content.Context
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ArrowGuideApplication
import com.example.data.AppLanguage
import com.example.data.AppSettings
import com.example.data.CalibrationProfile
import com.example.data.GuideSessionState
import com.example.data.HighlightColorPreset
import com.example.data.HighlightMode
import com.example.data.SpeedrunStats
import com.example.vision.DetectionOutcome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PermissionStatusUi(
    val overlayGranted: Boolean = false,
    val notificationGranted: Boolean = true,
    val autoTapServiceGranted: Boolean = false,
    val isXiaomiDevice: Boolean = false,
    val isTargetGameInstalled: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as ArrowGuideApplication
    private val settingsRepo = app.settingsRepository
    private val runtimeStore = app.runtimeStore

    private val _permissions = MutableStateFlow(PermissionStatusUi())
    val permissions: StateFlow<PermissionStatusUi> = _permissions.asStateFlow()

    val settings: StateFlow<AppSettings> = settingsRepo.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AppSettings()
    )

    val speedrunStats: StateFlow<SpeedrunStats> = settingsRepo.speedrunStats.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SpeedrunStats()
    )

    val sessionState: StateFlow<GuideSessionState> = runtimeStore.state

    private val _resolutionKey = MutableStateFlow(detectRealResolutionKey(application))
    val resolutionKey: StateFlow<String> = _resolutionKey.asStateFlow()

    val calibration: StateFlow<CalibrationProfile> = _resolutionKey
        .flatMapLatest { key -> settingsRepo.calibrationFlow(key) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = CalibrationProfile(resolutionKey = _resolutionKey.value)
        )

    init {
        refreshPermissions()
    }

    fun refreshPermissions() {
        val ctx = getApplication<Application>()
        val key = detectRealResolutionKey(ctx)
        _resolutionKey.value = key
        val parts = key.split("x")
        if (parts.size == 2) {
            runtimeStore.updateScreenMetrics(
                parts[0].toIntOrNull() ?: 1080,
                parts[1].toIntOrNull() ?: 2400
            )
        }
        _permissions.update {
            PermissionStatusUi(
                overlayGranted = PermissionHelpers.hasOverlayPermission(ctx),
                notificationGranted = PermissionHelpers.hasNotificationPermission(ctx),
                autoTapServiceGranted = PermissionHelpers.isAutoTapServiceEnabled(ctx),
                isXiaomiDevice = PermissionHelpers.isMiuiOrXiaomiDevice(),
                isTargetGameInstalled = PermissionHelpers.isTargetGameInstalled(ctx)
            )
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            settingsRepo.setOnboardingCompleted(true)
        }
    }

    fun toggleLanguageQuick() {
        val next = if (settings.value.language == AppLanguage.HINGLISH) {
            AppLanguage.ENGLISH
        } else {
            AppLanguage.HINGLISH
        }
        setLanguage(next)
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { settingsRepo.setLanguage(language) }
    }

    fun setDefaultHighlightMode(mode: HighlightMode) {
        viewModelScope.launch {
            settingsRepo.setDefaultHighlightMode(mode)
            runtimeStore.setActiveMode(mode)
        }
    }

    fun setHighlightColor(preset: HighlightColorPreset) {
        viewModelScope.launch { settingsRepo.setHighlightColor(preset) }
    }

    fun setCustomHighlightColor(argb: Long) {
        viewModelScope.launch { settingsRepo.setCustomHighlightColor(argb) }
    }

    fun setGlowIntensity(intensity: Float) {
        viewModelScope.launch { settingsRepo.setGlowIntensity(intensity) }
    }

    fun setScanIntervalMs(intervalMs: Long) {
        viewModelScope.launch { settingsRepo.setScanIntervalMs(intervalMs) }
    }

    fun setAutoTapDelayMs(delayMs: Long) {
        viewModelScope.launch { settingsRepo.setAutoTapDelayMs(delayMs) }
    }

    fun setShowStepNumbers(show: Boolean) {
        viewModelScope.launch { settingsRepo.setShowStepNumbers(show) }
    }

    fun setShowBlockedOutlines(show: Boolean) {
        viewModelScope.launch { settingsRepo.setShowBlockedOutlines(show) }
    }

    fun setShowExitPaths(show: Boolean) {
        viewModelScope.launch { settingsRepo.setShowExitPaths(show) }
    }

    fun setShakeToStopEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setShakeToStopEnabled(enabled) }
    }

    fun setHapticFeedbackEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setHapticFeedbackEnabled(enabled) }
    }

    fun setStealthMiniOrbEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setStealthMiniOrbEnabled(enabled) }
    }

    fun setDarkTheme(dark: Boolean) {
        viewModelScope.launch { settingsRepo.setDarkTheme(dark) }
    }

    fun setOverlayOffset(offsetX: Int, offsetY: Int) {
        viewModelScope.launch { settingsRepo.setOverlayOffset(offsetX, offsetY) }
    }

    fun saveCalibrationAndRetest(profile: CalibrationProfile, onFinished: () -> Unit) {
        viewModelScope.launch {
            settingsRepo.saveCalibration(profile)
            val lastBmp = runtimeStore.state.value.lastCapturedBitmap
            if (lastBmp != null) {
                val start = System.currentTimeMillis()
                val outcome = withContext(Dispatchers.Default) {
                    app.visionDetector.detect(lastBmp, profile)
                }
                val duration = System.currentTimeMillis() - start
                when (outcome) {
                    is DetectionOutcome.Found -> {
                        val det = outcome.detectedBoard
                        val solved = withContext(Dispatchers.Default) {
                            if (det.blockersById.isNotEmpty()) {
                                app.arrowSolver.solveFromBlockerGraph(
                                    arrowIds = det.board.arrows.map { it.id },
                                    blockersById = det.blockersById,
                                    weightById = det.visuals.mapValues { it.value.pixelCount }
                                )
                            } else {
                                app.arrowSolver.solve(det.board)
                            }
                        }
                        runtimeStore.updateCaptureResult(
                            bitmap = lastBmp,
                            detectedBoard = det,
                            solveResult = solved,
                            statusMessage = "Recalibrated (${det.board.arrows.size} arrows)",
                            durationMs = duration
                        )
                    }
                    is DetectionOutcome.BoardNotFound -> {
                        runtimeStore.updateCaptureResult(
                            bitmap = lastBmp,
                            detectedBoard = null,
                            solveResult = null,
                            statusMessage = outcome.reason,
                            durationMs = duration
                        )
                    }
                }
            }
            onFinished()
        }
    }

    fun resetCalibration(onFinished: () -> Unit) {
        viewModelScope.launch {
            settingsRepo.resetCalibration(_resolutionKey.value)
            onFinished()
        }
    }

    fun resetSpeedrunStats() {
        viewModelScope.launch {
            settingsRepo.resetSpeedrunStats()
        }
    }

    private fun detectRealResolutionKey(context: Context): String {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.maximumWindowMetrics.bounds
            "${bounds.width()}x${bounds.height()}"
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(metrics)
            "${metrics.widthPixels}x${metrics.heightPixels}"
        }
    }
}
