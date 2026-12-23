package com.example.autotap

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Opt-in Android AccessibilityService used exclusively to dispatch single, verified, ultra-short
 * taps onto highlighted safe arrows when the user explicitly toggles Safe Auto-Tap ON.
 *
 * Anti-Touch-Freeze Architecture:
 * - Uses an ultra-brief 25ms single non-continuing stroke (`willContinue = false`) so Android's
 *   InputDispatcher IMMEDIATELY releases synthetic touch control and NEVER locks the screen.
 * - Uses an atomic [tapsArmed] kill-switch checked synchronously on Main thread right before
 *   `dispatchGesture` — calling [disarmImmediately] on `ACTION_DOWN` blocks any in-flight tap in 0ms.
 * - Tracks synthetic tap timestamps so the floating HUD can detect genuine physical user touches
 *   elsewhere on screen and yield automatically.
 */
class ArrowAutoTapService : AccessibilityService() {

    companion object {
        private const val SYNTHETIC_TAP_DURATION_MS = 25L

        @Volatile
        private var activeInstance: ArrowAutoTapService? = null

        private val tapsArmed = AtomicBoolean(false)
        private val tapInFlight = AtomicBoolean(false)

        @Volatile
        private var lastSyntheticTapStartUptimeMs: Long = 0L

        @Volatile
        private var lastSyntheticTapEndUptimeMs: Long = 0L

        private val _isConnected = MutableStateFlow(false)
        val isConnectedFlow: StateFlow<Boolean> = _isConnected.asStateFlow()

        fun isConnected(): Boolean = activeInstance != null

        fun armTaps() {
            tapsArmed.set(true)
        }

        /**
         * Synchronously disarms all synthetic taps in 0ms (safe to call from `ACTION_DOWN` on UI thread).
         */
        fun disarmImmediately() {
            tapsArmed.set(false)
        }

        fun isTapsArmed(): Boolean = tapsArmed.get()

        /**
         * Returns true if a synthetic tap is currently active or finished within the last [graceMs],
         * allowing [OverlayController] to distinguish genuine physical user touches from our own taps.
         */
        fun isWithinSyntheticTapWindow(graceMs: Long = 260L): Boolean {
            if (tapInFlight.get()) return true
            val now = SystemClock.uptimeMillis()
            return (now - lastSyntheticTapEndUptimeMs) <= graceMs ||
                (now - lastSyntheticTapStartUptimeMs) <= (SYNTHETIC_TAP_DURATION_MS + graceMs)
        }

        /**
         * Dispatches ONE clean ultra-short non-continuing tap gesture at exact screen coordinates
         * `(screenX, screenY)`. Uses 25ms by default and 12ms in Ultra Turbo 20ms Mode — always
         * releasing InputDispatcher immediately so physical touchscreen NEVER freezes.
         */
        suspend fun performSafeTap(
            screenX: Float,
            screenY: Float,
            durationMs: Long = SYNTHETIC_TAP_DURATION_MS
        ): Boolean {
            val service = activeInstance ?: return false
            if (!tapsArmed.get()) return false
            if (screenX < 2f || screenY < 2f) return false
            if (!tapInFlight.compareAndSet(false, true)) return false

            val safeDuration = durationMs.coerceIn(10L, 45L)

            return try {
                withContext(Dispatchers.Main.immediate) {
                    // Re-check atomic kill-switch on Main thread immediately before dispatching!
                    if (!tapsArmed.get()) return@withContext false

                    val result = CompletableDeferred<Boolean>()
                    val tapPath = Path().apply { moveTo(screenX, screenY) }
                    // Ultra-short non-continuing stroke so physical touchscreen NEVER freezes!
                    val stroke = GestureDescription.StrokeDescription(
                        tapPath,
                        0L,
                        safeDuration
                    )
                    val gesture = GestureDescription.Builder()
                        .addStroke(stroke)
                        .build()

                    lastSyntheticTapStartUptimeMs = SystemClock.uptimeMillis()
                    val dispatched = runCatching {
                        service.dispatchGesture(
                            gesture,
                            object : GestureResultCallback() {
                                override fun onCompleted(gestureDescription: GestureDescription?) {
                                    lastSyntheticTapEndUptimeMs = SystemClock.uptimeMillis()
                                    result.complete(true)
                                }

                                override fun onCancelled(gestureDescription: GestureDescription?) {
                                    lastSyntheticTapEndUptimeMs = SystemClock.uptimeMillis()
                                    result.complete(false)
                                }
                            },
                            null
                        )
                    }.getOrDefault(false)

                    if (!dispatched) {
                        lastSyntheticTapEndUptimeMs = SystemClock.uptimeMillis()
                        false
                    } else {
                        withTimeoutOrNull(140L) { result.await() } ?: false
                    }
                }
            } finally {
                lastSyntheticTapEndUptimeMs = SystemClock.uptimeMillis()
                tapInFlight.set(false)
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        activeInstance = this
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally unused: this service never reads or logs screen content.
    }

    override fun onInterrupt() {
        disarmImmediately()
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        disarmImmediately()
        if (activeInstance === this) {
            activeInstance = null
        }
        _isConnected.value = false
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        disarmImmediately()
        if (activeInstance === this) {
            activeInstance = null
        }
        _isConnected.value = false
        super.onDestroy()
    }
}
