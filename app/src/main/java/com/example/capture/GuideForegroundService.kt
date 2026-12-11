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
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.example.ArrowGuideApplication
import com.example.MainActivity
import com.example.R
import com.example.data.AppLanguage
import com.example.data.AppSettings
import com.example.data.HighlightMode
import com.example.overlay.OverlayController
import com.example.solver.SolveResult
import com.example.vision.BoardDiffTracker
import com.example.vision.DetectionOutcome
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
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Android 14+ compliant MediaProjection Foreground Service.
 *
 * Manages:
 * - Foreground notification (foregroundServiceType="mediaProjection")
 * - On-demand screen capture via [ScreenCaptureManager]
 * - Pure Kotlin board detection + memoized DFS solving
 * - Floating bubble & touch-passthrough highlight overlay via [OverlayController]
 * - Auto-Scan polling (1.0s - 1.5s) with incremental diff tracking
 */
class GuideForegroundService : Service() {

    companion object {
        private const val CHANNEL_ID = "arrow_guide_overlay_channel"
        private const val NOTIFICATION_ID = 4107

        const val ACTION_START = "com.example.action.START_GUIDE"
        const val ACTION_STOP = "com.example.action.STOP_GUIDE"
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
    private var settingsJob: Job? = null
    private var currentSettings: AppSettings = AppSettings()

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
            onScanClick = { triggerManualScan(applyDefaultMode = true) },
            onNextMoveClick = { selectMode(HighlightMode.NEXT_MOVE) },
            onShowSafeClick = { selectMode(HighlightMode.SHOW_ALL_SAFE) },
            onFullSolutionClick = { selectMode(HighlightMode.FULL_SOLUTION) },
            onToggleAutoScanClick = { toggleAutoScan() },
            onCloseClick = { stopGuideGracefully() }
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

            ACTION_MANUAL_SCAN -> {
                triggerManualScan(applyDefaultMode = false)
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

                // Android 14+ CRITICAL: promote to foreground with MEDIA_PROJECTION type
                // BEFORE calling MediaProjectionManager.getMediaProjection().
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
                    app.runtimeStore.setActiveMode(settings.defaultHighlightMode)
                    pushVisualStateToOverlay()
                }
            }
        }
        return START_STICKY
    }

    private fun selectMode(mode: HighlightMode) {
        app.runtimeStore.setActiveMode(mode)
        if (app.runtimeStore.state.value.lastDetectedBoard == null) {
            triggerManualScan(applyDefaultMode = false)
        } else {
            pushVisualStateToOverlay()
        }
    }

    private fun toggleAutoScan() {
        val nextEnabled = !app.runtimeStore.state.value.isAutoScanEnabled
        app.runtimeStore.setAutoScanEnabled(nextEnabled)
        if (nextEnabled) {
            startAutoScanLoop()
            showToast(
                hinglish = "Auto-Scan ON ho gaya.",
                english = "Auto-Scan turned ON."
            )
        } else {
            autoScanJob?.cancel()
            autoScanJob = null
            showToast(
                hinglish = "Auto-Scan OFF ho gaya.",
                english = "Auto-Scan turned OFF."
            )
        }
        pushVisualStateToOverlay()
    }

    private fun startAutoScanLoop() {
        autoScanJob?.cancel()
        autoScanJob = serviceScope.launch {
            while (isActive && app.runtimeStore.state.value.isAutoScanEnabled) {
                performScanCycle(isAutoScan = true, applyDefaultMode = false)
                val interval = currentSettings.scanIntervalMs.coerceIn(1000L, 1500L)
                delay(interval)
            }
        }
    }

    private fun triggerManualScan(applyDefaultMode: Boolean) {
        serviceScope.launch {
            if (applyDefaultMode) {
                app.runtimeStore.setActiveMode(currentSettings.defaultHighlightMode)
            }
            performScanCycle(isAutoScan = false, applyDefaultMode = applyDefaultMode)
        }
    }

    private suspend fun performScanCycle(isAutoScan: Boolean, applyDefaultMode: Boolean) {
        if (!scanMutex.tryLock()) return
        try {
            val startTime = System.currentTimeMillis()
            app.runtimeStore.setScanning(true)
            pushVisualStateToOverlay()

            // Hide our own overlay cleanly for ~65ms so highlights don't pollute the screenshot.
            overlayController.setTemporarilyHiddenForCapture(true)
            delay(65L)
            val bitmap = captureManager.captureFrame()
            overlayController.setTemporarilyHiddenForCapture(false)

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
                    val prevState = app.runtimeStore.state.value
                    val prevSolved = prevState.lastSolveResult as? SolveResult.Solved

                    if (isAutoScan && prevState.lastDetectedBoard != null && prevSolved != null) {
                        val diff = withContext(Dispatchers.Default) {
                            app.diffTracker.reconcile(
                                previousBoard = prevState.lastDetectedBoard,
                                previousSolution = prevSolved,
                                newBoard = detectedBoard
                            )
                        }
                        when (diff) {
                            BoardDiffTracker.DiffResult.Unchanged -> {
                                // Board unchanged: keep current crisp highlights without flicker.
                                app.runtimeStore.updateCaptureResult(
                                    bitmap = bitmap,
                                    detectedBoard = prevState.lastDetectedBoard,
                                    solveResult = prevSolved,
                                    statusMessage = "Auto-Scan synced",
                                    durationMs = durationMs
                                )
                                return
                            }

                            is BoardDiffTracker.DiffResult.Advanced -> {
                                app.runtimeStore.updateCaptureResult(
                                    bitmap = bitmap,
                                    detectedBoard = diff.matchedBoard,
                                    solveResult = diff.updatedSolution,
                                    statusMessage = "Auto-advanced (-${diff.disappearedCount} arrow)",
                                    durationMs = durationMs
                                )
                                return
                            }

                            BoardDiffTracker.DiffResult.RequiresFullResolve -> {
                                // Fall through to full re-solve from scratch.
                            }
                        }
                    }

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
            overlayController.setTemporarilyHiddenForCapture(false)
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
            isScanning = state.isScanning,
            settings = currentSettings,
            realWidthPx = captureManager.realWidthPx,
            realHeightPx = captureManager.realHeightPx
        )
    }

    private fun stopGuideGracefully() {
        autoScanJob?.cancel()
        autoScanJob = null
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
            .addAction(0, getString(R.string.notification_action_stop), stopPending)
            .build()
    }

    override fun onDestroy() {
        autoScanJob?.cancel()
        settingsJob?.cancel()
        overlayController.hide()
        captureManager.release()
        app.runtimeStore.setServiceRunning(false)
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
