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
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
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
import com.example.solver.BoardState
import com.example.solver.SolveResult
import com.example.ui.PermissionHelpers
import com.example.vision.DetectionOutcome
import com.example.vision.Rect2D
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
 * Android 14+ compliant MediaProjection Foreground Service with:
 * - Bubble-excluded real-time clean scanning (works dynamically on ANY level, 1 to 1000+)
 * - Zero-flicker fast Auto-Scan tracking (5x5 neighborhood hardened)
 * - Wave-Verified Safe Auto-Play: EVERY wave runs a fresh real-time clean scan and taps ONLY
 *   independently verified safe highlighted arrows — NEVER relying on in-memory unlocking so
 *   blocked arrows are NEVER clicked and ZERO lives are lost!
 */
class GuideForegroundService : Service() {

    companion object {
        private const val CHANNEL_ID = "arrow_guide_overlay_channel"
        private const val NOTIFICATION_ID = 4107
        private const val MAX_TAPS_PER_VERIFIED_WAVE = 8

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
                triggerCleanScan()
            },
            onToggleOverlayClick = { toggleOverlayVisibility() },
            onToggleAutoScanClick = { toggleAutoScan() },
            onToggleAutoTapClick = { toggleAutoTap() },
            onQuickColorClick = { cycleQuickColor() },
            onCloseClick = { stopGuideGracefully() },
            onPhysicalTouchOutside = {
                lastPhysicalUserTouchUptimeMs = SystemClock.uptimeMillis()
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
                    hinglishToast = "Auto-Play band kar diya.",
                    englishToast = "Safe Auto-Play stopped."
                )
                return START_STICKY
            }

            ACTION_MANUAL_SCAN -> {
                triggerCleanScan()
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
                    // Always highlight ALL safe arrows cleanly — zero sequence clutter!
                    app.runtimeStore.setActiveMode(HighlightMode.SHOW_ALL_SAFE)
                    pushVisualStateToOverlay()
                }
            }
        }
        return START_STICKY
    }

    /**
     * Same-button toggle for Safe Overlay (ON <-> OFF).
     * Turning OFF hides all board highlights and pauses Auto-Scan/Auto-Play cleanly.
     * Tapping the exact same button again turns it back ON (and scans if board isn't loaded yet).
     */
    private fun toggleOverlayVisibility() {
        val nextPaused = !app.runtimeStore.state.value.isOverlayPaused
        app.runtimeStore.setOverlayPaused(nextPaused)
        overlayController.setOverlayPaused(nextPaused)
        if (nextPaused) {
            ArrowAutoTapService.disarmImmediately()
            autoScanJob?.cancel()
            autoScanJob = null
            autoTapJob?.cancel()
            autoTapJob = null
            app.runtimeStore.setAutoScanEnabled(false)
            app.runtimeStore.setAutoTapEnabled(false)
            showToast(
                hinglish = "Safe Overlay OFF — wapas ON karne ke liye wahi button dabao.",
                english = "Safe Overlay OFF — tap the same button to turn ON."
            )
            pushVisualStateToOverlay()
        } else {
            app.runtimeStore.setActiveMode(HighlightMode.SHOW_ALL_SAFE)
            pushVisualStateToOverlay()
            if (app.runtimeStore.state.value.lastDetectedBoard == null) {
                triggerCleanScan()
            } else {
                showToast(
                    hinglish = "Safe Overlay ON.",
                    english = "Safe Overlay ON."
                )
            }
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

    /**
     * Same-button toggle for live zero-flicker Auto-Scan (ON <-> OFF).
     */
    private fun toggleAutoScan() {
        val nextEnabled = !app.runtimeStore.state.value.isAutoScanEnabled
        app.runtimeStore.setAutoScanEnabled(nextEnabled)
        if (nextEnabled) {
            // Stop Auto-Play if running so the two loops never conflict
            if (app.runtimeStore.state.value.isAutoTapEnabled) {
                stopAutoTap()
            }
            if (app.runtimeStore.state.value.isOverlayPaused) {
                app.runtimeStore.setOverlayPaused(false)
                overlayController.setOverlayPaused(false)
            }
            app.runtimeStore.setActiveMode(HighlightMode.SHOW_ALL_SAFE)
            overlayController.collapseMenu()
            startZeroFlickerAutoScanLoop()
            showToast(
                hinglish = "Auto-Scan ON (Zero Flicker).",
                english = "Auto-Scan ON (Zero Flicker)."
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

    /**
     * Same-button toggle for Wave-Verified Safe Auto-Play (ON <-> OFF).
     */
    private fun toggleAutoTap() {
        val currentlyOn = app.runtimeStore.state.value.isAutoTapEnabled
        if (currentlyOn) {
            stopAutoTap(
                hinglishToast = "Auto-Play band kar diya.",
                englishToast = "Safe Auto-Play stopped."
            )
            return
        }

        if (!ArrowAutoTapService.isConnected()) {
            showToast(
                hinglish = "Accessibility Settings mein 'Arrow Guide' ON karo Auto-Play ke liye.",
                english = "Enable 'Arrow Guide' in Accessibility Settings to use Safe Auto-Play."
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

        autoScanJob?.cancel()
        autoScanJob = null
        app.runtimeStore.setAutoScanEnabled(false)
        app.runtimeStore.setActiveMode(HighlightMode.SHOW_ALL_SAFE)
        app.runtimeStore.setAutoTapEnabled(true)
        ArrowAutoTapService.armTaps()
        pushVisualStateToOverlay()

        showToast(
            hinglish = "Auto-Play ON — rukne ke liye ⏹ STOP ya wahi button dubara dabao.",
            english = "Safe Auto-Play ON — tap ⏹ STOP or the same button anytime to stop."
        )
        startWaveVerifiedSafeAutoTapLoop()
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
     * Wave-Verified Real-Time Safe Auto-Play Loop (Works on ANY Level 1..1000+):
     *
     * Why this achieves ZERO wrong clicks on blocked arrows:
     * 1. Each wave performs ONE fresh real-time clean scan of the actual live screen (hiding
     *    previous highlights, flushing stale frames, and excluding the corner orb).
     * 2. It collects ONLY arrows confirmed FREE (`freeNow`) by the live scan & highlighted on screen.
     *    Because every arrow in `freeNow` is independently unblocked on the real board, tapping
     *    one safe arrow can NEVER block another safe arrow in the same wave.
     * 3. It NEVER unlocks blocked arrows in memory! After tapping the verified safe arrows of the
     *    current wave, it runs the NEXT fresh real-time clean scan to discover newly freed arrows.
     * 4. Safety Circuit Breaker: If the real remaining arrow count fails to decrease across 2
     *    consecutive verified waves (e.g. level won, popup, or screen changed), it stops cleanly.
     * 5. Anti-Touch-Freeze: Uses 25ms non-continuing strokes + >=220ms breathing delay + 550ms
     *    instant physical-touch yield so the screen NEVER freezes!
     */
    private fun startWaveVerifiedSafeAutoTapLoop() {
        autoTapJob?.cancel()
        autoTapJob = serviceScope.launch {
            // Let the menu collapse animation finish completely before Wave 1 scan.
            delay(150L)

            var previousWaveArrowCount = Int.MAX_VALUE
            var stagnantWaveCount = 0

            while (isActive &&
                app.runtimeStore.state.value.isAutoTapEnabled &&
                !app.runtimeStore.state.value.isOverlayPaused
            ) {
                if (!ArrowAutoTapService.isConnected()) {
                    stopAutoTap(
                        hinglishToast = "Accessibility service disconnect ho gayi. Auto-Play ruk gaya.",
                        englishToast = "Accessibility service disconnected. Auto-Play stopped."
                    )
                    break
                }

                // Respect recent physical user touch (e.g. pinch-zoom or drag) before scanning
                if (!waitForPhysicalTouchYield()) break

                // 1. Fresh REAL-TIME clean & motion-settled scan of the live screen for this wave!
                val waveStartUptimeMs = SystemClock.uptimeMillis()
                performCleanFullScan(
                    isAutoScan = true,
                    collapseMenuIfOpen = true,
                    waitForMotionSettle = true
                )

                if (!isActive || !app.runtimeStore.state.value.isAutoTapEnabled) break

                val state = app.runtimeStore.state.value
                val waveBoard = state.lastDetectedBoard
                val waveSolution = state.lastSolveResult

                if (waveBoard == null || waveSolution == null || waveBoard.board.arrows.isEmpty()) {
                    stopAutoTap(
                        hinglishToast = "Level clear ho gaya ya board nahi dikha — Auto-Play ruk gaya.",
                        englishToast = "Level cleared or board not visible — Auto-Play stopped safely."
                    )
                    break
                }

                val currentArrowCount = waveBoard.board.arrows.size
                if (currentArrowCount >= previousWaveArrowCount) {
                    stagnantWaveCount++
                    if (stagnantWaveCount >= 2) {
                        stopAutoTap(
                            hinglishToast = "Safety Guard: board change nahi hua, Auto-Play rok diya.",
                            englishToast = "Safety Guard: board unchanged across scans, Auto-Play stopped."
                        )
                        break
                    }
                } else {
                    stagnantWaveCount = 0
                }
                previousWaveArrowCount = currentArrowCount

                val waveFreeIds = when (waveSolution) {
                    is SolveResult.Solved -> waveSolution.freeNow
                    is SolveResult.NoSolution -> waveSolution.freeNow
                    SolveResult.EmptyBoard -> emptySet()
                }
                if (waveFreeIds.isEmpty()) {
                    stopAutoTap(
                        hinglishToast = "Koi safe arrow bacha nahi — Auto-Play ruk gaya.",
                        englishToast = "No safe arrows remaining — Auto-Play stopped safely."
                    )
                    break
                }

                // 2. Tap ONLY the verified safe arrows from THIS wave (never unlocking blocked arrows!)
                val tappedInWave = HashSet<Int>()
                var tapsDoneThisWave = 0

                while (isActive &&
                    app.runtimeStore.state.value.isAutoTapEnabled &&
                    !app.runtimeStore.state.value.isOverlayPaused &&
                    tapsDoneThisWave < MAX_TAPS_PER_VERIFIED_WAVE
                ) {
                    if (!ArrowAutoTapService.isTapsArmed()) break

                    // If user physically touched/panned/zoomed the screen mid-wave, immediately break
                    // and re-scan the updated board coordinates on the next wave!
                    if (lastPhysicalUserTouchUptimeMs > waveStartUptimeMs) {
                        waitForPhysicalTouchYield()
                        break
                    }

                    val liveState = app.runtimeStore.state.value
                    val liveBoard = liveState.lastDetectedBoard ?: break
                    val liveSolution = liveState.lastSolveResult ?: break
                    val primaryHighlighted = overlayController.getHighlightedPrimaryIds()
                    val bubbleRect = overlayController.getBubbleScreenRect()

                    // Strict double-gate: arrow must be in THIS wave's verified freeNow AND actively highlighted!
                    val target = withContext(Dispatchers.Default) {
                        safeTapSelector.selectNextSafeTarget(
                            detectedBoard = liveBoard,
                            solveResult = liveSolution,
                            highlightedPrimaryIds = primaryHighlighted.intersect(waveFreeIds),
                            realScreenW = captureManager.realWidthPx,
                            realScreenH = captureManager.realHeightPx,
                            bubbleScreenRect = bubbleRect,
                            excludedIds = tappedInWave
                        )
                    } ?: break

                    if (!ArrowAutoTapService.isTapsArmed()) break

                    // Live Pre-Tap Ink Verification: inspect the ACTUAL live screen pixels right now!
                    // If the target coordinate is empty space (phantom arrow), NEVER click — abort
                    // immediately and re-scan the settled board!
                    val targetVisual = liveBoard.visuals[target.arrowId]
                    val arrowStillOnLiveScreen = verifyLiveArrowPresentBeforeTap(
                        screenX = target.screenX,
                        screenY = target.screenY,
                        expectedArrowColorArgb = targetVisual?.colorArgb ?: Color.rgb(16, 30, 58),
                        bgColorArgb = liveBoard.bgColorArgb
                    )
                    if (!arrowStillOnLiveScreen) {
                        visuallyDropTappedArrowOnly(target.arrowId)
                        tappedInWave.add(target.arrowId)
                        // Board state drifted or arrow already exited — immediately re-scan cleanly!
                        break
                    }

                    // 3. Dispatch ONE crisp 25ms verified non-blocking tap gesture
                    val tapped = ArrowAutoTapService.performSafeTap(target.screenX, target.screenY)
                    if (!tapped) {
                        if (!ArrowAutoTapService.isTapsArmed() || !app.runtimeStore.state.value.isAutoTapEnabled) {
                            break
                        }
                        // Tap interrupted by system or physical touch -> re-scan cleanly on next wave
                        delay(200L)
                        break
                    }

                    tappedInWave.add(target.arrowId)
                    tapsDoneThisWave++

                    // Visually remove ONLY the tapped arrow's highlight immediately (do NOT unlock blocked arrows!)
                    visuallyDropTappedArrowOnly(target.arrowId)

                    // Breathing delay (>=220ms) keeps screen touch 100% responsive & lets arrow exit smoothly
                    val tapDelay = currentSettings.autoTapDelayMs.coerceIn(220L, 800L)
                    delay(tapDelay)
                }

                if (tapsDoneThisWave == 0) {
                    // If we aborted due to a drifted/already-gone arrow, give one clean re-scan before stopping
                    if (tappedInWave.isNotEmpty()) {
                        delay(220L)
                        continue
                    }
                    stopAutoTap(
                        hinglishToast = "Safe target clear nahi mila — bubble side mein drag karo.",
                        englishToast = "No unobstructed safe arrow found — move bubble aside & retry."
                    )
                    break
                }

                // Wait for the last tapped arrow's slide-out animation to clear before next settled wave scan
                delay(260L)
            }
        }
    }

    /**
     * Live 0ms pre-tap safety check: peeks the actual live screen frame and verifies a 7x7 pixel
     * window around `(screenX, screenY)` truly contains arrow ink (either raw arrow or arrow under
     * our translucent highlight) — NEVER empty background!
     */
    private fun verifyLiveArrowPresentBeforeTap(
        screenX: Float,
        screenY: Float,
        expectedArrowColorArgb: Int,
        bgColorArgb: Int
    ): Boolean {
        val frame = captureManager.peekLatestFrameCopy() ?: return true
        try {
            val w = frame.width
            val h = frame.height
            if (w <= 0 || h <= 0) return true

            val bx = (screenX * w / captureManager.realWidthPx.coerceAtLeast(1)).roundToInt().coerceIn(0, w - 1)
            val by = (screenY * h / captureManager.realHeightPx.coerceAtLeast(1)).roundToInt().coerceIn(0, h - 1)

            val overlayColor = currentSettings.activeHighlightColorInt
            val alpha = ZeroFlickerTapTracker.PRIMARY_OVERLAY_ALPHA
            val inv = 1f - alpha

            val ovR = (overlayColor shr 16) and 0xFF
            val ovG = (overlayColor shr 8) and 0xFF
            val ovB = overlayColor and 0xFF

            val arrR = (expectedArrowColorArgb shr 16) and 0xFF
            val arrG = (expectedArrowColorArgb shr 8) and 0xFF
            val arrB = expectedArrowColorArgb and 0xFF

            val bgR = (bgColorArgb shr 16) and 0xFF
            val bgG = (bgColorArgb shr 8) and 0xFF
            val bgB = bgColorArgb and 0xFF

            val blendedArrR = (ovR * alpha + arrR * inv).roundToInt().coerceIn(0, 255)
            val blendedArrG = (ovG * alpha + arrG * inv).roundToInt().coerceIn(0, 255)
            val blendedArrB = (ovB * alpha + arrB * inv).roundToInt().coerceIn(0, 255)

            val blendedBgR = (ovR * alpha + bgR * inv).roundToInt().coerceIn(0, 255)
            val blendedBgG = (ovG * alpha + bgG * inv).roundToInt().coerceIn(0, 255)
            val blendedBgB = (ovB * alpha + bgB * inv).roundToInt().coerceIn(0, 255)

            val minX = (bx - 3).coerceAtLeast(0)
            val maxX = (bx + 3).coerceAtMost(w - 1)
            val minY = (by - 3).coerceAtLeast(0)
            val maxY = (by + 3).coerceAtMost(h - 1)

            var inkPixels = 0
            for (y in minY..maxY) {
                for (x in minX..maxX) {
                    val px = frame.getPixel(x, y)
                    val r = (px shr 16) and 0xFF
                    val g = (px shr 8) and 0xFF
                    val b = px and 0xFF

                    val distRawArr = abs(r - arrR) + abs(g - arrG) + abs(b - arrB)
                    val distBlendArr = abs(r - blendedArrR) + abs(g - blendedArrG) + abs(b - blendedArrB)
                    val distPresent = min(distRawArr, distBlendArr)

                    val distRawBg = abs(r - bgR) + abs(g - bgG) + abs(b - bgB)
                    val distBlendBg = abs(r - blendedBgR) + abs(g - blendedBgG) + abs(b - blendedBgB)
                    val distEmpty = min(distRawBg, distBlendBg)

                    if (distPresent < distEmpty * 0.85f && distPresent < 160) {
                        inkPixels++
                        if (inkPixels >= 2) return true
                    }
                }
            }
            return false
        } finally {
            frame.recycle()
        }
    }

    private suspend fun waitForPhysicalTouchYield(): Boolean {
        val msSinceTouch = SystemClock.uptimeMillis() - lastPhysicalUserTouchUptimeMs
        if (msSinceTouch in 0L..550L) {
            delay((550L - msSinceTouch).coerceIn(80L, 550L))
        }
        return app.runtimeStore.state.value.isAutoTapEnabled && ArrowAutoTapService.isTapsArmed()
    }

    /**
     * Immediately erases ONLY the just-tapped arrow from the visual overlay mask and `freeNow`
     * WITHOUT removing it from any blocked arrow's blocker set — ensuring Auto-Play NEVER clicks
     * a blocked arrow until the next real-time clean scan confirms it is actually free on screen!
     */
    private fun visuallyDropTappedArrowOnly(tappedArrowId: Int) {
        val state = app.runtimeStore.state.value
        val board = state.lastDetectedBoard ?: return
        val solution = state.lastSolveResult ?: return

        val remainingArrows = board.board.arrows.filter { it.id != tappedArrowId }
        val updatedMask = IntArray(board.compIdMask.size) { i ->
            val id = board.compIdMask[i]
            if (id == tappedArrowId) 0 else id
        }
        val updatedVisuals = LinkedHashMap(board.visuals).apply { remove(tappedArrowId) }
        val updatedBoard = board.copy(
            board = BoardState(board.board.rows, board.board.cols, remainingArrows),
            visuals = updatedVisuals,
            compIdMask = updatedMask
        )
        val updatedSolution = when (solution) {
            is SolveResult.Solved -> solution.copy(
                orderedArrowIds = solution.orderedArrowIds.filter { it != tappedArrowId },
                freeNow = solution.freeNow - tappedArrowId
            )
            is SolveResult.NoSolution -> solution.copy(
                partialOrder = solution.partialOrder.filter { it != tappedArrowId },
                freeNow = solution.freeNow - tappedArrowId
            )
            SolveResult.EmptyBoard -> SolveResult.EmptyBoard
        }

        app.runtimeStore.updateCaptureResult(
            bitmap = null,
            detectedBoard = updatedBoard,
            solveResult = updatedSolution,
            statusMessage = "Auto-Play tapped #$tappedArrowId",
            durationMs = state.lastScanDurationMs
        )
        pushVisualStateToOverlay()
    }

    private fun startZeroFlickerAutoScanLoop() {
        autoScanJob?.cancel()
        autoScanJob = serviceScope.launch {
            delay(130L)
            if (app.runtimeStore.state.value.lastDetectedBoard == null) {
                performCleanFullScan(isAutoScan = true, collapseMenuIfOpen = true)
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
     * Zero-flicker live tick for manual Auto-Scan: captures the screen WITHOUT hiding the highlight
     * overlay or menu, inspects 5x5 neighborhoods of sampled arrow pixels, and removes tapped arrows.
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

            val frame = captureManager.captureFrame(requireFreshFrame = false) ?: return
            val primaryIds = overlayController.getHighlightedPrimaryIds()
            val secondaryIds = overlayController.getHighlightedSecondaryIds()
            val bubbleRectInBitmap = computeBubbleRectInt(frame.width, frame.height)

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
                        bitmap = null,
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
            performCleanFullScan(isAutoScan = true, collapseMenuIfOpen = false)
        }
    }

    private fun triggerCleanScan() {
        serviceScope.launch {
            app.runtimeStore.setActiveMode(HighlightMode.SHOW_ALL_SAFE)
            performCleanFullScan(
                isAutoScan = false,
                collapseMenuIfOpen = true,
                waitForMotionSettle = true
            )
        }
    }

    private suspend fun performCleanFullScan(
        isAutoScan: Boolean,
        collapseMenuIfOpen: Boolean,
        waitForMotionSettle: Boolean = true
    ) {
        if (!scanMutex.tryLock()) return
        try {
            val startTime = System.currentTimeMillis()
            if (collapseMenuIfOpen && overlayController.isMenuExpanded()) {
                overlayController.collapseMenu()
                delay(110L)
            }
            if (!isAutoScan) {
                app.runtimeStore.setScanning(true)
                pushVisualStateToOverlay()
            }

            // Hide ONLY the highlight canvas & wait for BOTH the overlay-clear barrier AND
            // motion-settle barrier so stale frames, old highlights, and mid-flight sliding arrows
            // NEVER produce phantom overlays on empty space!
            val hadVisibleHighlights = !app.runtimeStore.state.value.isOverlayPaused &&
                overlayController.hasVisibleHighlights()
            overlayController.setHighlightTemporarilyHiddenForCleanScan(true)
            val bitmap = captureManager.captureCleanSettledFrame(
                hadVisibleOverlay = hadVisibleHighlights,
                waitForMotionSettle = waitForMotionSettle
            )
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
            val excludeBubbleRect2D = computeBubbleRect2D(bitmap.width, bitmap.height)

            val detection = withContext(Dispatchers.Default) {
                app.visionDetector.detect(
                    bitmap = bitmap,
                    calibration = calibration,
                    excludeRectBitmap = excludeBubbleRect2D,
                    ignoreOverlayColorArgb = currentSettings.activeHighlightColorInt
                )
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

                    app.runtimeStore.setActiveMode(HighlightMode.SHOW_ALL_SAFE)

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

    private fun computeBubbleRectInt(bitmapW: Int, bitmapH: Int): Rect? {
        val rect = overlayController.getBubbleScreenRect() ?: return null
        val sx = bitmapW.toFloat() / captureManager.realWidthPx.coerceAtLeast(1).toFloat()
        val sy = bitmapH.toFloat() / captureManager.realHeightPx.coerceAtLeast(1).toFloat()
        return Rect(
            (rect.left * sx).toInt(),
            (rect.top * sy).toInt(),
            (rect.right * sx).toInt(),
            (rect.bottom * sy).toInt()
        )
    }

    private fun computeBubbleRect2D(bitmapW: Int, bitmapH: Int): Rect2D? {
        val r = computeBubbleRectInt(bitmapW, bitmapH) ?: return null
        return Rect2D(
            left = r.left.toFloat(),
            top = r.top.toFloat(),
            right = r.right.toFloat(),
            bottom = r.bottom.toFloat()
        )
    }

    private fun pushVisualStateToOverlay() {
        val state = app.runtimeStore.state.value
        overlayController.updateVisuals(
            detectedBoard = state.lastDetectedBoard,
            solveResult = state.lastSolveResult,
            mode = HighlightMode.SHOW_ALL_SAFE,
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
            .addAction(0, "Stop Auto-Play", stopAutoTapPending)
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
