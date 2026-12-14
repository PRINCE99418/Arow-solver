package com.example.capture

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import com.example.autotap.ArrowAutoTapService
import kotlin.math.sqrt

/**
 * Hardware Accelerometer Shake-to-Emergency-Stop detector.
 *
 * Registered ONLY while Ultra Turbo or Auto-Play is actively running (zero idle battery drain).
 * Requires 2 sharp acceleration spikes (> 2.45g) within 450ms so normal handheld tapping never
 * false-triggers, while a quick firm wrist shake disarms all taps in 0ms!
 */
class ShakeEmergencyStopDetector(
    context: Context,
    private val onShakeDetected: () -> Unit
) : SensorEventListener {

    companion object {
        private const val SHAKE_G_THRESHOLD = 2.45f
        private const val DOUBLE_SPIKE_WINDOW_MS = 450L
        private const val MIN_SPIKE_GAP_MS = 70L
        private const val TRIGGER_COOLDOWN_MS = 1200L
    }

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val accelerometer: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    @Volatile
    private var isListening = false
    private var lastSpikeUptimeMs = 0L
    private var spikeCount = 0
    private var lastTriggerUptimeMs = 0L

    fun startListening() {
        if (isListening || sensorManager == null || accelerometer == null) return
        lastSpikeUptimeMs = 0L
        spikeCount = 0
        isListening = sensorManager.registerListener(
            this,
            accelerometer,
            SensorManager.SENSOR_DELAY_GAME
        )
    }

    fun stopListening() {
        if (!isListening) return
        isListening = false
        spikeCount = 0
        runCatching { sensorManager?.unregisterListener(this) }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (!isListening || event == null || event.values.size < 3) return
        val gx = event.values[0] / SensorManager.GRAVITY_EARTH
        val gy = event.values[1] / SensorManager.GRAVITY_EARTH
        val gz = event.values[2] / SensorManager.GRAVITY_EARTH
        val gForce = sqrt(gx * gx + gy * gy + gz * gz)

        if (gForce < SHAKE_G_THRESHOLD) return

        val now = SystemClock.uptimeMillis()
        if (now - lastTriggerUptimeMs < TRIGGER_COOLDOWN_MS) return

        if (now - lastSpikeUptimeMs > DOUBLE_SPIKE_WINDOW_MS) {
            spikeCount = 1
            lastSpikeUptimeMs = now
        } else if (now - lastSpikeUptimeMs >= MIN_SPIKE_GAP_MS) {
            spikeCount++
            lastSpikeUptimeMs = now
            if (spikeCount >= 2) {
                spikeCount = 0
                lastTriggerUptimeMs = now
                // 0ms hardware disarm BEFORE posting callback
                ArrowAutoTapService.disarmImmediately()
                onShakeDetected()
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
