package com.example.data

import android.graphics.Bitmap
import com.example.solver.SolveResult
import com.example.vision.DetectedBoard
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class GuideSessionState(
    val isServiceRunning: Boolean = false,
    val hasMediaProjectionToken: Boolean = false,
    val isAutoScanEnabled: Boolean = false,
    val isAutoTapEnabled: Boolean = false,
    val isTurboModeEnabled: Boolean = false,
    val isAutoChainEnabled: Boolean = false,
    val isStandbyNextLevel: Boolean = false,
    val liveEtaLabel: String? = null,
    val isOverlayPaused: Boolean = false,
    val isScanning: Boolean = false,
    val activeMode: HighlightMode = HighlightMode.SHOW_ALL_SAFE,
    val lastCapturedBitmap: Bitmap? = null,
    val lastDetectedBoard: DetectedBoard? = null,
    val lastSolveResult: SolveResult? = null,
    val lastStatusMessage: String? = null,
    val lastCaptureTimestampMs: Long = 0L,
    val lastScanDurationMs: Long = 0L,
    val screenWidthPx: Int = 1080,
    val screenHeightPx: Int = 2400
) {
    val resolutionKey: String get() = "${screenWidthPx}x${screenHeightPx}"
}

/**
 * Shared reactive store connecting the foreground capture service, floating overlays,
 * and Compose UI screens (Home, Calibration, Debug View).
 */
class GuideRuntimeStore {
    private val _state = MutableStateFlow(GuideSessionState())
    val state: StateFlow<GuideSessionState> = _state.asStateFlow()

    fun updateScreenMetrics(widthPx: Int, heightPx: Int) {
        if (widthPx <= 0 || heightPx <= 0) return
        _state.update { it.copy(screenWidthPx = widthPx, screenHeightPx = heightPx) }
    }

    fun setServiceRunning(running: Boolean) {
        _state.update {
            it.copy(
                isServiceRunning = running,
                hasMediaProjectionToken = if (!running) false else it.hasMediaProjectionToken,
                isAutoScanEnabled = if (!running) false else it.isAutoScanEnabled,
                isAutoTapEnabled = if (!running) false else it.isAutoTapEnabled,
                isTurboModeEnabled = if (!running) false else it.isTurboModeEnabled,
                isAutoChainEnabled = if (!running) false else it.isAutoChainEnabled,
                isStandbyNextLevel = if (!running) false else it.isStandbyNextLevel,
                liveEtaLabel = if (!running) null else it.liveEtaLabel,
                isOverlayPaused = if (!running) false else it.isOverlayPaused,
                isScanning = if (!running) false else it.isScanning
            )
        }
    }

    fun setHasMediaProjection(granted: Boolean) {
        _state.update { it.copy(hasMediaProjectionToken = granted) }
    }

    fun setAutoScanEnabled(enabled: Boolean) {
        _state.update { it.copy(isAutoScanEnabled = enabled) }
    }

    fun setAutoTapEnabled(enabled: Boolean) {
        _state.update { it.copy(isAutoTapEnabled = enabled) }
    }

    fun setTurboModeEnabled(enabled: Boolean) {
        _state.update {
            it.copy(
                isTurboModeEnabled = enabled,
                isStandbyNextLevel = if (!enabled) false else it.isStandbyNextLevel,
                liveEtaLabel = if (!enabled && !it.isAutoTapEnabled) null else it.liveEtaLabel
            )
        }
    }

    fun setAutoChainEnabled(enabled: Boolean) {
        _state.update {
            it.copy(
                isAutoChainEnabled = enabled,
                isStandbyNextLevel = if (!enabled) false else it.isStandbyNextLevel
            )
        }
    }

    fun setStandbyNextLevel(standby: Boolean) {
        _state.update { it.copy(isStandbyNextLevel = standby) }
    }

    fun setLiveEtaLabel(label: String?) {
        _state.update { it.copy(liveEtaLabel = label) }
    }

    fun setOverlayPaused(paused: Boolean) {
        _state.update {
            it.copy(
                isOverlayPaused = paused,
                isAutoTapEnabled = if (paused) false else it.isAutoTapEnabled,
                isTurboModeEnabled = if (paused) false else it.isTurboModeEnabled,
                isStandbyNextLevel = if (paused) false else it.isStandbyNextLevel,
                liveEtaLabel = if (paused) null else it.liveEtaLabel
            )
        }
    }

    fun setScanning(scanning: Boolean) {
        _state.update { it.copy(isScanning = scanning) }
    }

    fun setActiveMode(mode: HighlightMode) {
        _state.update { it.copy(activeMode = mode) }
    }

    fun updateCaptureResult(
        bitmap: Bitmap?,
        detectedBoard: DetectedBoard?,
        solveResult: SolveResult?,
        statusMessage: String?,
        durationMs: Long
    ) {
        _state.update { prev ->
            prev.copy(
                lastCapturedBitmap = bitmap ?: prev.lastCapturedBitmap,
                lastDetectedBoard = detectedBoard,
                lastSolveResult = solveResult,
                lastStatusMessage = statusMessage,
                lastCaptureTimestampMs = System.currentTimeMillis(),
                lastScanDurationMs = durationMs
            )
        }
    }

    fun clearSessionOverlayData() {
        _state.update {
            it.copy(
                lastDetectedBoard = null,
                lastSolveResult = null,
                lastStatusMessage = null
            )
        }
    }
}
