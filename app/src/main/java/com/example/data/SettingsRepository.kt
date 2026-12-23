package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.arrowGuideDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "arrow_guide_prefs"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val DEFAULT_MODE = stringPreferencesKey("default_highlight_mode")
        val HIGHLIGHT_COLOR = stringPreferencesKey("highlight_color")
        val CUSTOM_COLOR_ARGB = longPreferencesKey("custom_highlight_color_argb")
        val GLOW_INTENSITY = floatPreferencesKey("glow_intensity")
        val SCAN_INTERVAL_MS = longPreferencesKey("scan_interval_ms")
        val AUTO_TAP_DELAY_MS = longPreferencesKey("auto_tap_delay_ms")
        val SHOW_STEP_NUMBERS = booleanPreferencesKey("show_step_numbers")
        val SHOW_BLOCKED_OUTLINES = booleanPreferencesKey("show_blocked_outlines")
        val SHOW_EXIT_PATHS = booleanPreferencesKey("show_exit_paths")
        val SHAKE_TO_STOP = booleanPreferencesKey("shake_to_stop")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val STEALTH_MINI_ORB = booleanPreferencesKey("stealth_mini_orb")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val STAT_LEVELS_CLEARED = intPreferencesKey("stat_levels_cleared")
        val STAT_TOTAL_ARROWS = intPreferencesKey("stat_total_arrows")
        val STAT_BEST_CLEAR_MS = longPreferencesKey("stat_best_clear_ms")
        val STAT_LAST_CLEAR_MS = longPreferencesKey("stat_last_clear_ms")
        val STAT_PEAK_APS = floatPreferencesKey("stat_peak_aps")
        val OVERLAY_OFFSET_X = intPreferencesKey("overlay_offset_x_px")
        val OVERLAY_OFFSET_Y = intPreferencesKey("overlay_offset_y_px")
    }

    val settings: Flow<AppSettings> = context.arrowGuideDataStore.data.map { prefs ->
        val language = prefs[Keys.LANGUAGE]?.let {
            runCatching { AppLanguage.valueOf(it) }.getOrNull()
        } ?: AppLanguage.HINGLISH

        val mode = prefs[Keys.DEFAULT_MODE]?.let {
            runCatching { HighlightMode.valueOf(it) }.getOrNull()
        } ?: HighlightMode.SHOW_ALL_SAFE

        val color = prefs[Keys.HIGHLIGHT_COLOR]?.let {
            runCatching { HighlightColorPreset.valueOf(it) }.getOrNull()
        } ?: HighlightColorPreset.EMERALD_NEON

        val customArgb = prefs[Keys.CUSTOM_COLOR_ARGB] ?: color.colorHex

        AppSettings(
            language = language,
            defaultHighlightMode = mode,
            highlightColor = color,
            customHighlightColorArgb = customArgb,
            glowIntensity = (prefs[Keys.GLOW_INTENSITY] ?: 0.85f).coerceIn(0.2f, 1.0f),
            scanIntervalMs = (prefs[Keys.SCAN_INTERVAL_MS] ?: 100L).coerceIn(80L, 1000L),
            autoTapDelayMs = (prefs[Keys.AUTO_TAP_DELAY_MS] ?: 90L).coerceIn(60L, 600L),
            showStepNumbers = prefs[Keys.SHOW_STEP_NUMBERS] ?: true,
            showBlockedOutlines = prefs[Keys.SHOW_BLOCKED_OUTLINES] ?: false,
            showExitPaths = prefs[Keys.SHOW_EXIT_PATHS] ?: false,
            shakeToStopEnabled = prefs[Keys.SHAKE_TO_STOP] ?: true,
            hapticFeedbackEnabled = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            stealthMiniOrbEnabled = prefs[Keys.STEALTH_MINI_ORB] ?: false,
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            hasCompletedOnboarding = prefs[Keys.ONBOARDING_DONE] ?: false,
            overlayOffsetXPx = (prefs[Keys.OVERLAY_OFFSET_X] ?: 0).coerceIn(-24, 24),
            overlayOffsetYPx = (prefs[Keys.OVERLAY_OFFSET_Y] ?: 0).coerceIn(-24, 24)
        )
    }

    suspend fun currentSettings(): AppSettings = settings.first()

    val speedrunStats: Flow<SpeedrunStats> = context.arrowGuideDataStore.data.map { prefs ->
        SpeedrunStats(
            levelsCleared = prefs[Keys.STAT_LEVELS_CLEARED] ?: 0,
            totalArrowsCleared = prefs[Keys.STAT_TOTAL_ARROWS] ?: 0,
            bestClearTimeMs = prefs[Keys.STAT_BEST_CLEAR_MS] ?: 0L,
            lastClearTimeMs = prefs[Keys.STAT_LAST_CLEAR_MS] ?: 0L,
            peakArrowsPerSec = prefs[Keys.STAT_PEAK_APS] ?: 0f
        )
    }

    suspend fun recordLevelClear(arrowsCleared: Int, clearDurationMs: Long) {
        if (arrowsCleared <= 0 || clearDurationMs <= 0L) return
        val aps = (arrowsCleared * 1000f / clearDurationMs.coerceAtLeast(100L).toFloat())
            .coerceIn(0f, 120f)
        context.arrowGuideDataStore.edit { prefs ->
            val prevLevels = prefs[Keys.STAT_LEVELS_CLEARED] ?: 0
            val prevArrows = prefs[Keys.STAT_TOTAL_ARROWS] ?: 0
            val prevBest = prefs[Keys.STAT_BEST_CLEAR_MS] ?: 0L
            val prevPeak = prefs[Keys.STAT_PEAK_APS] ?: 0f

            prefs[Keys.STAT_LEVELS_CLEARED] = prevLevels + 1
            prefs[Keys.STAT_TOTAL_ARROWS] = prevArrows + arrowsCleared
            prefs[Keys.STAT_LAST_CLEAR_MS] = clearDurationMs
            if (prevBest <= 0L || clearDurationMs < prevBest) {
                prefs[Keys.STAT_BEST_CLEAR_MS] = clearDurationMs
            }
            if (aps > prevPeak) {
                prefs[Keys.STAT_PEAK_APS] = aps
            }
        }
    }

    suspend fun resetSpeedrunStats() {
        context.arrowGuideDataStore.edit { prefs ->
            prefs[Keys.STAT_LEVELS_CLEARED] = 0
            prefs[Keys.STAT_TOTAL_ARROWS] = 0
            prefs[Keys.STAT_BEST_CLEAR_MS] = 0L
            prefs[Keys.STAT_LAST_CLEAR_MS] = 0L
            prefs[Keys.STAT_PEAK_APS] = 0f
        }
    }

    suspend fun setXrayEnabled(enabled: Boolean) {
        context.arrowGuideDataStore.edit { prefs ->
            prefs[Keys.SHOW_EXIT_PATHS] = enabled
            prefs[Keys.SHOW_BLOCKED_OUTLINES] = enabled
        }
    }

    fun calibrationFlow(resolutionKey: String): Flow<CalibrationProfile> {
        val safeKey = resolutionKey.replace(Regex("[^0-9x]"), "_")
        val leftKey = floatPreferencesKey("cal_${safeKey}_left")
        val topKey = floatPreferencesKey("cal_${safeKey}_top")
        val rightKey = floatPreferencesKey("cal_${safeKey}_right")
        val bottomKey = floatPreferencesKey("cal_${safeKey}_bottom")
        val rowsKey = intPreferencesKey("cal_${safeKey}_rows")
        val colsKey = intPreferencesKey("cal_${safeKey}_cols")
        val manualKey = booleanPreferencesKey("cal_${safeKey}_manual")

        return context.arrowGuideDataStore.data.map { prefs ->
            CalibrationProfile(
                resolutionKey = resolutionKey,
                leftFrac = (prefs[leftKey] ?: 0.06f).coerceIn(0.0f, 0.45f),
                topFrac = (prefs[topKey] ?: 0.19f).coerceIn(0.02f, 0.45f),
                rightFrac = (prefs[rightKey] ?: 0.94f).coerceIn(0.55f, 1.0f),
                bottomFrac = (prefs[bottomKey] ?: 0.80f).coerceIn(0.50f, 0.98f),
                gridRows = (prefs[rowsKey] ?: 7).coerceIn(3, 48),
                gridCols = (prefs[colsKey] ?: 7).coerceIn(3, 48),
                useManualCrop = prefs[manualKey] ?: false
            )
        }
    }

    suspend fun currentCalibration(resolutionKey: String): CalibrationProfile =
        calibrationFlow(resolutionKey).first()

    suspend fun saveCalibration(profile: CalibrationProfile) {
        val safeKey = profile.resolutionKey.replace(Regex("[^0-9x]"), "_")
        context.arrowGuideDataStore.edit { prefs ->
            prefs[floatPreferencesKey("cal_${safeKey}_left")] = profile.leftFrac.coerceIn(0.0f, 0.45f)
            prefs[floatPreferencesKey("cal_${safeKey}_top")] = profile.topFrac.coerceIn(0.02f, 0.45f)
            prefs[floatPreferencesKey("cal_${safeKey}_right")] = profile.rightFrac.coerceIn(0.55f, 1.0f)
            prefs[floatPreferencesKey("cal_${safeKey}_bottom")] = profile.bottomFrac.coerceIn(0.50f, 0.98f)
            prefs[intPreferencesKey("cal_${safeKey}_rows")] = profile.gridRows.coerceIn(3, 48)
            prefs[intPreferencesKey("cal_${safeKey}_cols")] = profile.gridCols.coerceIn(3, 48)
            prefs[booleanPreferencesKey("cal_${safeKey}_manual")] = profile.useManualCrop
        }
    }

    suspend fun resetCalibration(resolutionKey: String) {
        saveCalibration(CalibrationProfile(resolutionKey = resolutionKey))
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.arrowGuideDataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun setDefaultHighlightMode(mode: HighlightMode) {
        context.arrowGuideDataStore.edit { it[Keys.DEFAULT_MODE] = mode.name }
    }

    suspend fun setHighlightColor(preset: HighlightColorPreset) {
        context.arrowGuideDataStore.edit {
            it[Keys.HIGHLIGHT_COLOR] = preset.name
            it[Keys.CUSTOM_COLOR_ARGB] = preset.colorHex
        }
    }

    suspend fun setCustomHighlightColor(argb: Long) {
        context.arrowGuideDataStore.edit {
            it[Keys.CUSTOM_COLOR_ARGB] = (argb or 0xFF000000L)
        }
    }

    suspend fun setGlowIntensity(intensity: Float) {
        context.arrowGuideDataStore.edit { it[Keys.GLOW_INTENSITY] = intensity.coerceIn(0.2f, 1.0f) }
    }

    suspend fun setScanIntervalMs(intervalMs: Long) {
        context.arrowGuideDataStore.edit { it[Keys.SCAN_INTERVAL_MS] = intervalMs.coerceIn(80L, 1000L) }
    }

    suspend fun setAutoTapDelayMs(delayMs: Long) {
        context.arrowGuideDataStore.edit { it[Keys.AUTO_TAP_DELAY_MS] = delayMs.coerceIn(60L, 600L) }
    }

    suspend fun setShowStepNumbers(show: Boolean) {
        context.arrowGuideDataStore.edit { it[Keys.SHOW_STEP_NUMBERS] = show }
    }

    suspend fun setShowBlockedOutlines(show: Boolean) {
        context.arrowGuideDataStore.edit { it[Keys.SHOW_BLOCKED_OUTLINES] = show }
    }

    suspend fun setShowExitPaths(show: Boolean) {
        context.arrowGuideDataStore.edit { it[Keys.SHOW_EXIT_PATHS] = show }
    }

    suspend fun setShakeToStopEnabled(enabled: Boolean) {
        context.arrowGuideDataStore.edit { it[Keys.SHAKE_TO_STOP] = enabled }
    }

    suspend fun setHapticFeedbackEnabled(enabled: Boolean) {
        context.arrowGuideDataStore.edit { it[Keys.HAPTIC_FEEDBACK] = enabled }
    }

    suspend fun setStealthMiniOrbEnabled(enabled: Boolean) {
        context.arrowGuideDataStore.edit { it[Keys.STEALTH_MINI_ORB] = enabled }
    }

    suspend fun setDarkTheme(dark: Boolean) {
        context.arrowGuideDataStore.edit { it[Keys.DARK_THEME] = dark }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.arrowGuideDataStore.edit { it[Keys.ONBOARDING_DONE] = completed }
    }

    suspend fun setOverlayOffset(offsetX: Int, offsetY: Int) {
        context.arrowGuideDataStore.edit {
            it[Keys.OVERLAY_OFFSET_X] = offsetX.coerceIn(-24, 24)
            it[Keys.OVERLAY_OFFSET_Y] = offsetY.coerceIn(-24, 24)
        }
    }
}
