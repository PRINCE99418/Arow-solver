package com.example.capture

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.Rect
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.example.ArrowGuideApplication
import com.example.MainActivity
import com.example.R
import com.example.autotap.ArrowAutoTapService
import com.example.autotap.SafeTapTargetSelector
import com.example.data.AppLanguage
import com.example.data.AppSettings
import com.example.data.HighlightColorPreset
import com.example.data.HighlightMode
import com.example.overlay.OverlayController
import com.example.solver.SolveResult
import com.example.ui.PermissionHelpers
import com.example.vision.DetectionOutcome
import com.example.vision.ZeroFlickerTapTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

/**
 * Android 14+ compliant MediaProjection Foreground Service with ZERO-FLICKER fast Auto-Scan.
 *
 * Key responsiveness architecture:
 * - Manual Scan performs one clean capture (briefly hiding only highlights, NEVER hiding the menu!).
 * - Auto-Scan polls every ~250-350ms WITHOUT hiding the overlay or menu (0.0ms flicker!),
 *   using [ZeroFlickerTapTracker] to detect tapped arrows instantly (<2ms) through the translucent
 *   overlay and remove them immediately from screen!
 * - Pause/Hide button temporarily removes all board overlays until resumed without losing
 *   screen capture permission.
 */
class GuideForegroundService : Service() {

    companion object {
        private const val CHANNEL_ID = "arrow_guide_overlay_channel"
        private const val NOTIFICATION_ID = 4107

        const val ACTION_START = "com.example.action.START_GUIDE"
        const val ACTION_STOP = "com.example.action.STOP_GUIDE"
        const val ACTION_STOP_AUTOTAP = "com.example.action.STOP_AUTOTAP"
        const val ACTION_MANUAL_SCAN = "com.example.action.MANUAL_SCAN"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"

        fun createStartIntent(context: Context, resultCode: Int, data: Intent): Intent {
            return Intent(context, GuideForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }
        }

        fun createStopIntent(context: Context): Intent {
            return Intent(context, GuideForegroundService::class.java).apply {
                action = ACTION_STOP
            }
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val scanMutex = Mutex()

    private lateinit var app: ArrowGuideApplication
    private lateinit var captureManager: ScreenCaptureManager
    private lateinit var overlayController: OverlayController

    private var autoScanJob: Job? = null
    private var autoTapJob: Job? = null
    private var settingsJob: Job? = null
    private var currentSettings: AppSettings = AppSettings()
    private val safeTapSelector = SafeTapTargetSelector()

    @Volatile
    private var lastPhysicalUserTouchUptimeMs: Long = 0L

    override fun onCreate() {
        super.onCreate()
        app = application as ArrowGuideApplication
        createNotificationChannel()

        captureManager = ScreenCaptureManager(
            context = this,
            onProjectionStopped = {
                serviceScope.launch(Dispatchers.Main.immediate) {
                    stopGuideGracefully()
                }
            }
        )

        overlayController = OverlayController(
            context = this,
            onScanClick = {
                if (app.runtimeStore.state.value.isOverlayPaused) {
                    app.runtimeStore.setOverlayPaused(false)
                    overlayController.setOverlayPaused(false)
                }
                triggerCleanScan(applyDefaultMode = true)
            },
            onTogglePauseOverlayClick = { togglePauseOverlay() },
            onShowSafeClick = { selectMode(HighlightMode.SHOW_ALL_SAFE) },
            onNextMoveClick = { selectMode(HighlightMode.NEXT_MOVE) },
            onBestUnblockerClick = { selectMode(HighlightMode.BEST_UNBLOCKER) },
            onChainPreviewClick = { selectMode(HighlightMode.CHAIN_PREVIEW) },
            onFullSolutionClick = { selectMode(HighlightMode.FULL_SOLUTION) },
            onToggleExitPathsClick = { toggleExitPaths() },
            onToggleAutoScanClick = { toggleAutoScan() },
            onToggleAutoTapClick = { toggleAutoTap() },
            onQuickColorClick = { cycleQuickColor() },
            onCloseClick = { stopGuideGracefully() },
            onPhysicalTouchOutside = {
                lastPhysicalUserTouchUptimeMs = android.os.SystemClock.uptimeMillis()
            }
        )

        settingsJob = serviceScope.launch {
            app.settingsRepository.settings.collectLatest { settings ->
                currentSettings = settings
                pushVisualStateToOverlay()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopGuideGracefully()
                return START_NOT_STICKY
            }

            ACTION_STOP_AUTOTAP -> {
                stopAutoTap(
                    hinglishToast = "Safe Auto-Tap band kar diya.",
                    englishToast = "Safe Auto-Tap stopped."
                )
                return START_STICKY
            }

            ACTION_MANUAL_SCAN -> {
                triggerCleanScan(applyDefaultMode = false)
                return START_STICKY
            }

            ACTION_START -> {
                if (!Settings.canDrawOverlays(this)) {
                    showToast(
                        hinglish = "Pehle Overlay permission allow karo.",
                        english = "Please grant Overlay permission first."
                    )
                    stopSelf()
                    return START_NOT_STICKY
                }

                val notification = buildNotification()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }

                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }

                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    showToast(
                        hinglish = "Screen capture permission nahi mili.",
                        english = "Screen capture permission was not granted."
                    )
                    stopGuideGracefully()
                    return START_NOT_STICKY
                }

                val projectionManager =
                    getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                val projection = runCatching {
                    projectionManager.getMediaProjection(resultCode, resultData)
                }.getOrNull()

                if (projection == null) {
                    showToast(
                        hinglish = "Screen capture start nahi ho paya. Dobara Start Guide dabao.",
                        english = "Could not start screen capture. Press Start Guide again."
                    )
                    stopGuideGracefully()
                    return START_NOT_STICKY
                }

                captureManager.start(projection)
                app.runtimeStore.updateScreenMetrics(
                    captureManager.realWidthPx,
                    captureManager.realHeightPx
                )

                val overlayShown = overlayController.show(
                    captureManager.realWidthPx,
                    captureManager.realHeightPx
                )
                if (!overlayShown) {
                    showToast(
                        hinglish = "Floating bubble dikhane mein error aaya. Overlay permission check karo.",
                        english = "Unable to display overlay. Check Overlay permission."
                    )
                    stopGuideGracefully()
                    return START_NOT_STICKY
                }

                serviceScope.launch {
                    val settings = app.settingsRepository.currentSettings()
                    currentSettings = settings
                    app.runtimeStore.setHasMediaProjection(true)
                    app.runtimeStore.setServiceRunning(true)
                    app.runtimeStore.setOverlayPaused(false)
                    app.runtimeStore.setActiveMode(settings.defaultHighlightMode)
                    pushVisualStateToOverlay()
                }
            }
        }
        return START_STICKY
    }

    private fun togglePauseOverlay() {
        val nextPaused = !app.runtimeStore.state.value.isOverlayPaused
        app.runtimeStore.setOverlayPaused(nextPaused)
        overlayController.setOverlayPaused(nextPaused)
        if (nextPaused) {
            ArrowAutoTapService.disarmImmediately()
            autoScanJob?.cancel()
            autoScanJob = null
            autoTapJob?.cancel()
            autoTapJob = null
            app.runtimeStore.setAutoTapEnabled(false)
            showToast(
                hinglish = "Overlay temporarily chhup gaya. Wapas lane ke liye ▶ dabao.",
                english = "Overlay hidden temporarily. Tap ▶ to resume."
            )
        } else {
            if (app.runtimeStore.state.value.isAutoScanEnabled) {
                startZeroFlickerAutoScanLoop()
            }
            showToast(
                hinglish = "Overlay wapas chalu ho gaya.",
                english = "Overlay resumed."
            )
        }
        pushVisualStateToOverlay()
    }

    private fun selectMode(mode: HighlightMode) {
        if (app.runtimeStore.state.value.isOverlayPaused) {
            app.runtimeStore.setOverlayPaused(false)
            overlayController.setOverlayPaused(false)
        }
        app.runtimeStore.setActiveMode(mode)
        if (app.runtimeStore.state.value.lastDetectedBoard == null) {
            triggerCleanScan(applyDefaultMode = false)
        } else {
            pushVisualStateToOverlay()
        }
    }

    private fun toggleExitPaths() {
        serviceScope.launch {
            val next = !currentSettings.showExitPaths
            app.settingsRepository.setShowExitPaths(next)
        }
    }

    private fun cycleQuickColor() {
        serviceScope.launch {
            val presets = HighlightColorPreset.entries
            val currentIdx = presets.indexOfFirst { it.colorHex == currentSettings.customHighlightColorArgb }
            val nextPreset = presets[(currentIdx + 1) % presets.size]
            app.settingsRepository.setHighlightColor(nextPreset)
        }
    }

    private fun toggleAutoScan() {
        val nextEnabled = !app.runtimeStore.state.value.isAutoScanEnabled
        app.runtimeStore.setAutoScanEnabled(nextEnabled)
        if (nextEnabled) {
            if (app.runtimeStore.state.value.isOverlayPaused) {
                app.runtimeStore.setOverlayPaused(false)
                overlayController.setOverlayPaused(false)
            }
            startZeroFlickerAutoScanLoop()
            showToast(
                hinglish = "Fast Auto-Scan ON (Zero Flicker).",
                english = "Fast Auto-Scan ON (Zero Flicker)."
            )
        } else {
            autoScanJob?.cancel()
            autoScanJob = null
            showToast(
                hinglish = "Auto-Scan OFF.",
                english = "Auto-Scan OFF."
            )
        }
        pushVisualStateToOverlay()
    }

    private fun toggleAutoTap() {
        val currentlyOn = app.runtimeStore.state.value.isAutoTapEnabled
        if (currentlyOn) {
            stopAutoTap(
                hinglishToast = "Safe Auto-Tap band kar diya.",
                englishToast = "Safe Auto-Tap stopped."
            )
            return
        }

        if (!ArrowAutoTapService.isConnected()) {
            showToast(
                hinglish = "Accessibility Settings mein 'Arrow Guide' ON karo Safe Auto-Tap ke liye.",
                english = "Enable 'Arrow Guide' in Accessibility Settings to use Safe Auto-Tap."
            )
            PermissionHelpers.openAccessibilitySettings(this)
            return
        }

        // Collapse floating HUD to corner orb so no arrows on the board are blocked by the menu.
        overlayController.collapseMenu()

        if (app.runtimeStore.state.value.isOverlayPaused) {
            app.runtimeStore.setOverlayPaused(false)
            overlayController.setOverlayPaused(false)
        }

        // Stop standalone Auto-Scan while Safe Auto-Tap runs (Auto-Tap already performs live zero-flicker tracking).
        autoScanJob?.cancel()
        autoScanJob = null
        app.runtimeStore.setAutoScanEnabled(false)
        app.runtimeStore.setAutoTapEnabled(true)
        ArrowAutoTapService.armTaps()
        pushVisualStateToOverlay()

        showToast(
            hinglish = "Safe Auto-Tap ON — rukne ke liye ⏹ STOP ya wahi button dubara dabao.",
            english = "Safe Auto-Tap ON — tap ⏹ STOP or the same button anytime to stop instantly."
        )
        startSafeAutoTapLoop()
    }

    private fun stopAutoTap(hinglishToast: String? = null, englishToast: String? = null) {
        ArrowAutoTapService.disarmImmediately()
        autoTapJob?.cancel()
        autoTapJob = null
        app.runtimeStore.setAutoTapEnabled(false)
        pushVisualStateToOverlay()
        if (hinglishToast != null && englishToast != null) {
            showToast(hinglishToast, englishToast)
        }
    }

    /**
     * Zero-False-Tap Safe Auto-Tap Loop:
     * - Strictly taps ONLY arrows that are BOTH confirmed safe (`freeNow`) AND actively highlighted.
     * - Picks the deepest isolated pixel of that arrow's exact mask (never a bounding-box center).
     * - Re-verifies every tap via ZeroFlickerTapTracker before moving on.
     * - Safety circuit breaker: automatically pauses if an arrow fails to exit twice, or if the
     *   board finishes / screen changes — guaranteeing ZERO false taps and ZERO lost lives!
     */
    private fun startSafeAutoTapLoop() {
        autoTapJob?.cancel()
        autoTapJob = serviceScope.launch {
            val failedCounts = HashMap<Int, Int>()
            var consecutiveMisses = 0

            // Wait briefly for the collapsed menu animation to finish before scanning.
            delay(140L)

            // Ensure we have a fresh clean board before tapping anything.
            if (app.runtimeStore.state.value.lastDetectedBoard == null) {
                performCleanFullScan(isAutoScan = true, applyDefaultMode = false)
            }

            while (isActive &&
                app.runtimeStore.state.value.isAutoTapEnabled &&
                !app.runtimeStore.state.value.isOverlayPaused
            ) {
                if (!ArrowAutoTapService.isConnected()) {
                    stopAutoTap(
                        hinglishToast = "Accessibility service disconnect ho gayi. Auto-Tap ruk gaya.",
                        englishToast = "Accessibility service disconnected. Auto-Tap stopped."
                    )
                    break
                }

                // 1. Live zero-flicker sync first to drop any already-exited arrows
                val syncStatus = performZeroFlickerSyncForAutoTap()
                if (syncStatus == AutoTapSyncOutcome.NEEDS_CLEAN_RESCAN) {
                    failedCounts.clear()
                    consecutiveMisses = 0
                    performCleanFullScan(isAutoScan = true, applyDefaultMode = false)
                    delay(120L)
                }

                val state = app.runtimeStore.state.value
                val board = state.lastDetectedBoard
                val solution = state.lastSolveResult

                if (board == null || solution == null) {
                    stopAutoTap(
                        hinglishToast = "Board clear ho gaya ya screen badal gayi — Auto-Tap ruk gaya.",
                        englishToast = "Level cleared or board not visible — Auto-Tap stopped safely."
                    )
                    break
                }

                val freeNow = when (solution) {
                    is SolveResult.Solved -> solution.freeNow
                    is SolveResult.NoSolution -> solution.freeNow
                    SolveResult.EmptyBoard -> emptySet()
                }
                if (freeNow.isEmpty()) {
                    // Try one clean rescan in case new arrows were revealed; if still 0 safe, stop safely!
                    performCleanFullScan(isAutoScan = true, applyDefaultMode = false)
                    val refreshedSol = app.runtimeStore.state.value.lastSolveResult
                    val refreshedFree = when (refreshedSol) {
                        is SolveResult.Solved -> refreshedSol.freeNow
                        is SolveResult.NoSolution -> refreshedSol.freeNow
                        else -> emptySet()
                    }
                    if (refreshedFree.isEmpty()) {
                        stopAutoTap(
                            hinglishToast = "Koi safe arrow bacha nahi — Auto-Tap ruk gaya.",
                            englishToast = "No safe arrows remaining — Auto-Tap stopped safely."
                        )
                        break
                    }
                    continue
                }

                val primaryHighlighted = overlayController.getHighlightedPrimaryIds()
                val bubbleRect = overlayController.getBubbleScreenRect()
                val skippedIds = failedCounts.filterValues { it >= 2 }.keys

                // 2. Pick strictly verified, isolated safe arrow pixel (NEVER a blocked arrow!)
                val target = withContext(Dispatchers.Default) {
                    safeTapSelector.selectNextSafeTarget(
                        detectedBoard = board,
                        solveResult = solution,
                        highlightedPrimaryIds = primaryHighlighted,
                        realScreenW = captureManager.realWidthPx,
                        realScreenH = captureManager.realHeightPx,
                        bubbleScreenRect = bubbleRect,
                        excludedIds = skippedIds
                    )
                }

                if (target == null) {
                    stopAutoTap(
                        hinglishToast = "Safe target clear nahi mila — Auto-Tap safety stop.",
                        englishToast = "No unobstructed safe target — Auto-Tap paused for safety."
                    )
                    break
                }

                // Anti-Touch-Freeze Yield: if the user physically touched/swiped the screen recently,
                // yield for 550ms so the phone's touch stays 100% smooth and never fights the user!
                val msSinceUserTouch = android.os.SystemClock.uptimeMillis() - lastPhysicalUserTouchUptimeMs
                if (msSinceUserTouch in 0L..550L) {
                    delay((550L - msSinceUserTouch).coerceIn(80L, 550L))
                    continue
                }

                if (!ArrowAutoTapService.isTapsArmed()) break

                // 3. Dispatch ONE crisp 25ms verified non-blocking tap gesture
                val tapped = ArrowAutoTapService.performSafeTap(target.screenX, target.screenY)
                if (!tapped) {
                    if (!ArrowAutoTapService.isTapsArmed() || !app.runtimeStore.state.value.isAutoTapEnabled) {
                        break
                    }
                    consecutiveMisses++
                    if (consecutiveMisses >= 2) {
                        stopAutoTap(
                            hinglishToast = "Tap interrupt hua — safety ke liye Auto-Tap ruk gaya.",
                            englishToast = "Tap interrupted — Auto-Tap paused for safety."
                        )
                        break
                    }
                    delay(220L)
                    continue
                }

                // 4. Wait configured breathing window (min 220ms) so physical touch NEVER freezes!
                val tapDelay = currentSettings.autoTapDelayMs.coerceIn(220L, 800L)
                delay(tapDelay)

                if (!isActive || !app.runtimeStore.state.value.isAutoTapEnabled) break

                // 5. Verify disappearance immediately (zero-flicker!)
                var verify = performZeroFlickerSyncForAutoTap()
                if (verify == AutoTapSyncOutcome.NO_CHANGE) {
                    // One short grace beat for longer arrow slide-out animations
                    delay(150L)
                    verify = performZeroFlickerSyncForAutoTap()
                }

                when (verify) {
                    AutoTapSyncOutcome.ARROWS_REMOVED -> {
                        failedCounts.remove(target.arrowId)
                        consecutiveMisses = 0
                    }

                    AutoTapSyncOutcome.NEEDS_CLEAN_RESCAN -> {
                        failedCounts.clear()
                        consecutiveMisses = 0
                        performCleanFullScan(isAutoScan = true, applyDefaultMode = false)
                        delay(120L)
                    }

                    AutoTapSyncOutcome.NO_CHANGE -> {
                        failedCounts[target.arrowId] = (failedCounts[target.arrowId] ?: 0) + 1
                        consecutiveMisses++
                        if (consecutiveMisses >= 2) {
                            stopAutoTap(
                                hinglishToast = "Safety Guard: tap confirm nahi hua, Auto-Tap roka gaya (0 false tap).",
                                englishToast = "Safety Guard: tap unconfirmed, Auto-Tap paused to protect lives."
                            )
                            break
                        }
                    }
                }
            }
        }
    }

    private enum class AutoTapSyncOutcome {
        NO_CHANGE,
        ARROWS_REMOVED,
        NEEDS_CLEAN_RESCAN
    }

    private suspend fun performZeroFlickerSyncForAutoTap(): AutoTapSyncOutcome {
        if (!scanMutex.tryLock()) return AutoTapSyncOutcome.NO_CHANGE
        try {
            val state = app.runtimeStore.state.value
            val prevBoard = state.lastDetectedBoard
            val prevSolution = state.lastSolveResult
            if (prevBoard == null || prevSolution == null) {
                return AutoTapSyncOutcome.NEEDS_CLEAN_RESCAN
            }

            val frame = captureManager.captureFrame() ?: return AutoTapSyncOutcome.NO_CHANGE
            val primaryIds = overlayController.getHighlightedPrimaryIds()
            val secondaryIds = overlayController.getHighlightedSecondaryIds()
            val bubbleScreenRect = overlayController.getBubbleScreenRect()

            val bubbleRectInBitmap = bubbleScreenRect?.let { rect ->
                val sx = frame.width.toFloat() / captureManager.realWidthPx.coerceAtLeast(1).toFloat()
                val sy = frame.height.toFloat() / captureManager.realHeightPx.coerceAtLeast(1).toFloat()
                Rect(
                    (rect.left * sx).toInt(),
                    (rect.top * sy).toInt(),
                    (rect.right * sx).toInt(),
                    (rect.bottom * sy).toInt()
                )
            }

            val trackStart = System.currentTimeMillis()
            val trackResult = withContext(Dispatchers.Default) {
                app.tapTracker.inspectLiveFrame(
                    frame = frame,
                    currentBoard = prevBoard,
                    currentSolution = prevSolution,
                    highlightedPrimaryIds = primaryIds,
                    highlightedSecondaryIds = secondaryIds,
                    primaryColorArgb = currentSettings.activeHighlightColorInt,
                    secondaryColorArgb = Color.rgb(56, 189, 248),
                    bubbleExcludeRectBitmap = bubbleRectInBitmap
                )
            }
            val elapsedMs = System.currentTimeMillis() - trackStart
            frame.recycle()

            return when (trackResult) {
                ZeroFlickerTapTracker.TrackResult.NoChange -> AutoTapSyncOutcome.NO_CHANGE
                is ZeroFlickerTapTracker.TrackResult.ArrowsRemoved -> {
                    app.runtimeStore.updateCaptureResult(
                        bitmap = null,
                        detectedBoard = trackResult.updatedBoard,
                        solveResult = trackResult.updatedSolution,
                        statusMessage = "Auto-Tap cleared -${trackResult.removedIds.size}",
                        durationMs = elapsedMs
                    )
                    pushVisualStateToOverlay()
                    AutoTapSyncOutcome.ARROWS_REMOVED
                }
                ZeroFlickerTapTracker.TrackResult.NeedsCleanRescan -> AutoTapSyncOutcome.NEEDS_CLEAN_RESCAN
            }
        } finally {
            scanMutex.unlock()
        }
    }

    private fun startZeroFlickerAutoScanLoop() {
        autoScanJob?.cancel()
        autoScanJob = serviceScope.launch {
            // If we don't have a scanned board yet, do ONE clean initial scan right away.
            if (app.runtimeStore.state.value.lastDetectedBoard == null) {
                performCleanFullScan(isAutoScan = true, applyDefaultMode = false)
            }

            while (isActive &&
                app.runtimeStore.state.value.isAutoScanEnabled &&
                !app.runtimeStore.state.value.isOverlayPaused
            ) {
                val interval = currentSettings.scanIntervalMs.coerceIn(250L, 1500L)
                delay(interval)
                if (!app.runtimeStore.state.value.isAutoScanEnabled ||
                    app.runtimeStore.state.value.isOverlayPaused
                ) {
                    break
                }
                performZeroFlickerAutoTick()
            }
        }
    }

    /**
     * Zero-flicker live tick: captures the screen WITHOUT hiding the highlight overlay or menu,
     * inspects sampled arrow core pixels in <2ms, and immediately drops any tapped arrow!
     */
    private suspend fun performZeroFlickerAutoTick() {
        if (!scanMutex.tryLock()) return
        var needsFullRescan = false
        try {
            val state = app.runtimeStore.state.value
            val prevBoard = state.lastDetectedBoard
            val prevSolution = state.lastSolveResult

            if (prevBoard == null || prevSolution == null) {
                needsFullRescan = true
                return
            }

            // Capture live frame directly — ZERO overlay hiding, ZERO menu flicker!
            val frame = captureManager.captureFrame() ?: return
            val primaryIds = overlayController.getHighlightedPrimaryIds()
            val secondaryIds = overlayController.getHighlightedSecondaryIds()
            val bubbleScreenRect = overlayController.getBubbleScreenRect()

            val bubbleRectInBitmap = bubbleScreenRect?.let { rect ->
                val sx = frame.width.toFloat() / captureManager.realWidthPx.coerceAtLeast(1).toFloat()
                val sy = frame.height.toFloat() / captureManager.realHeightPx.coerceAtLeast(1).toFloat()
                Rect(
                    (rect.left * sx).toInt(),
                    (rect.top * sy).toInt(),
                    (rect.right * sx).toInt(),
                    (rect.bottom * sy).toInt()
                )
            }

            val trackStart = System.currentTimeMillis()
            val trackResult = withContext(Dispatchers.Default) {
                app.tapTracker.inspectLiveFrame(
                    frame = frame,
                    currentBoard = prevBoard,
                    currentSolution = prevSolution,
                    highlightedPrimaryIds = primaryIds,
                    highlightedSecondaryIds = secondaryIds,
                    primaryColorArgb = currentSettings.activeHighlightColorInt,
                    secondaryColorArgb = Color.rgb(56, 189, 248),
                    bubbleExcludeRectBitmap = bubbleRectInBitmap
                )
            }
            val elapsedMs = System.currentTimeMillis() - trackStart

            when (trackResult) {
                ZeroFlickerTapTracker.TrackResult.NoChange -> {
                    frame.recycle()
                }

                is ZeroFlickerTapTracker.TrackResult.ArrowsRemoved -> {
                    frame.recycle()
                    app.runtimeStore.updateCaptureResult(
                        bitmap = null, // Keep crisp clean board bitmap for Debug/Calibration
                        detectedBoard = trackResult.updatedBoard,
                        solveResult = trackResult.updatedSolution,
                        statusMessage = "Instant update (-${trackResult.removedIds.size})",
                        durationMs = elapsedMs
                    )
                    pushVisualStateToOverlay()
                }

                ZeroFlickerTapTracker.TrackResult.NeedsCleanRescan -> {
                    frame.recycle()
                    needsFullRescan = true
                }
            }
        } finally {
            scanMutex.unlock()
        }

        if (needsFullRescan &&
            app.runtimeStore.state.value.isAutoScanEnabled &&
            !app.runtimeStore.state.value.isOverlayPaused
        ) {
            performCleanFullScan(isAutoScan = true, applyDefaultMode = false)
        }
    }

    private fun triggerCleanScan(applyDefaultMode: Boolean) {
        serviceScope.launch {
            if (applyDefaultMode) {
                app.runtimeStore.setActiveMode(currentSettings.defaultHighlightMode)
            }
            performCleanFullScan(isAutoScan = false, applyDefaultMode = applyDefaultMode)
        }
    }

    private suspend fun performCleanFullScan(isAutoScan: Boolean, applyDefaultMode: Boolean) {
        if (!scanMutex.tryLock()) return
        try {
            val startTime = System.currentTimeMillis()
            if (!isAutoScan) {
                app.runtimeStore.setScanning(true)
                pushVisualStateToOverlay()
            }

            // Hide ONLY the highlight canvas briefly for a clean initial capture; NEVER hide the bubble menu!
            overlayController.setHighlightTemporarilyHiddenForCleanScan(true)
            delay(45L)
            val bitmap = captureManager.captureFrame()
            overlayController.setHighlightTemporarilyHiddenForCleanScan(false)

            if (bitmap == null) {
                if (!isAutoScan) {
                    showToast(
                        hinglish = "Screen capture fail ho gaya. Game kholo aur Scan dabao.",
                        english = "Screen capture failed. Open the game and press Scan."
                    )
                }
                return
            }

            val resolutionKey = "${captureManager.realWidthPx}x${captureManager.realHeightPx}"
            val calibration = app.settingsRepository.currentCalibration(resolutionKey)

            val detection = withContext(Dispatchers.Default) {
                app.visionDetector.detect(bitmap, calibration)
            }
            val durationMs = System.currentTimeMillis() - startTime

            when (detection) {
                is DetectionOutcome.BoardNotFound -> {
                    app.runtimeStore.updateCaptureResult(
                        bitmap = bitmap,
                        detectedBoard = null,
                        solveResult = null,
                        statusMessage = detection.reason,
                        durationMs = durationMs
                    )
                    if (!isAutoScan) {
                        showToast(
                            hinglish = "Board nahi mila, game kholo aur Scan dabao.",
                            english = "Board not found, open the game and press Scan."
                        )
                    }
                }

                is DetectionOutcome.Found -> {
                    val detectedBoard = detection.detectedBoard
                    val solved = withContext(Dispatchers.Default) {
                        if (detectedBoard.blockersById.isNotEmpty()) {
                            app.arrowSolver.solveFromBlockerGraph(
                                arrowIds = detectedBoard.board.arrows.map { it.id },
                                blockersById = detectedBoard.blockersById,
                                weightById = detectedBoard.visuals.mapValues { it.value.pixelCount }
                            )
                        } else {
                            app.arrowSolver.solve(detectedBoard.board)
                        }
                    }

                    if (applyDefaultMode) {
                        app.runtimeStore.setActiveMode(currentSettings.defaultHighlightMode)
                    }

                    when (solved) {
                        is SolveResult.Solved -> {
                            app.runtimeStore.updateCaptureResult(
                                bitmap = bitmap,
                                detectedBoard = detectedBoard,
                                solveResult = solved,
                                statusMessage = "Solved ${solved.orderedArrowIds.size} arrows (${solved.freeNow.size} free)",
                                durationMs = durationMs
                            )
                        }

                        is SolveResult.NoSolution -> {
                            app.runtimeStore.updateCaptureResult(
                                bitmap = bitmap,
                                detectedBoard = detectedBoard,
                                solveResult = solved,
                                statusMessage = solved.reason,
                                durationMs = durationMs
                            )
                            if (!isAutoScan && solved.freeNow.isEmpty()) {
                                showToast(
                                    hinglish = "Detection galat lag rahi hai, Calibration kholo.",
                                    english = "Detection may be wrong, open Calibration."
                                )
                            }
                        }

                        SolveResult.EmptyBoard -> {
                            app.runtimeStore.updateCaptureResult(
                                bitmap = bitmap,
                                detectedBoard = null,
                                solveResult = solved,
                                statusMessage = "Empty board",
                                durationMs = durationMs
                            )
                            if (!isAutoScan) {
                                showToast(
                                    hinglish = "Board nahi mila, game kholo aur Scan dabao.",
                                    english = "Board not found, open the game and press Scan."
                                )
                            }
                        }
                    }
                }
            }
        } finally {
            overlayController.setHighlightTemporarilyHiddenForCleanScan(false)
            app.runtimeStore.setScanning(false)
            pushVisualStateToOverlay()
            scanMutex.unlock()
        }
    }

    private fun pushVisualStateToOverlay() {
        val state = app.runtimeStore.state.value
        overlayController.updateVisuals(
            detectedBoard = state.lastDetectedBoard,
            solveResult = state.lastSolveResult,
            mode = state.activeMode,
            isAutoScan = state.isAutoScanEnabled,
            isAutoTap = state.isAutoTapEnabled,
            isOverlayPaused = state.isOverlayPaused,
            isScanning = state.isScanning,
            settings = currentSettings,
            realWidthPx = captureManager.realWidthPx,
            realHeightPx = captureManager.realHeightPx
        )
    }

    private fun stopGuideGracefully() {
        ArrowAutoTapService.disarmImmediately()
        autoScanJob?.cancel()
        autoScanJob = null
        autoTapJob?.cancel()
        autoTapJob = null
        overlayController.hide()
        captureManager.release()
        app.runtimeStore.setServiceRunning(false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun showToast(hinglish: String, english: String) {
        val msg = if (currentSettings.language == AppLanguage.HINGLISH) hinglish else english
        Toast.makeText(applicationContext, msg, Toast.LENGTH_SHORT).show()
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopAutoTapIntent = Intent(this, GuideForegroundService::class.java).apply {
            action = ACTION_STOP_AUTOTAP
        }
        val stopAutoTapPending = PendingIntent.getService(
            this,
            2,
            stopAutoTapIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopPending = PendingIntent.getService(
            this,
            1,
            createStopIntent(this),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text))
            .setOngoing(true)
            .setContentIntent(openPending)
            .addAction(0, "Stop Auto-Tap", stopAutoTapPending)
            .addAction(0, getString(R.string.notification_action_stop), stopPending)
            .build()
    }

    override fun onDestroy() {
        ArrowAutoTapService.disarmImmediately()
        autoScanJob?.cancel()
        autoTapJob?.cancel()
        settingsJob?.cancel()
        overlayController.hide()
        captureManager.release()
        app.runtimeStore.setServiceRunning(false)
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
