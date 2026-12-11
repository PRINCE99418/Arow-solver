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
        val GLOW_INTENSITY = floatPreferencesKey("glow_intensity")
        val SCAN_INTERVAL_MS = longPreferencesKey("scan_interval_ms")
        val SHOW_STEP_NUMBERS = booleanPreferencesKey("show_step_numbers")
        val SHOW_BLOCKED_OUTLINES = booleanPreferencesKey("show_blocked_outlines")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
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

        AppSettings(
            language = language,
            defaultHighlightMode = mode,
            highlightColor = color,
            glowIntensity = (prefs[Keys.GLOW_INTENSITY] ?: 0.8f).coerceIn(0.2f, 1.0f),
            scanIntervalMs = (prefs[Keys.SCAN_INTERVAL_MS] ?: 1200L).coerceIn(1000L, 1500L),
            showStepNumbers = prefs[Keys.SHOW_STEP_NUMBERS] ?: true,
            showBlockedOutlines = prefs[Keys.SHOW_BLOCKED_OUTLINES] ?: false,
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            hasCompletedOnboarding = prefs[Keys.ONBOARDING_DONE] ?: false
        )
    }

    suspend fun currentSettings(): AppSettings = settings.first()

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
                gridRows = (prefs[rowsKey] ?: 7).coerceIn(3, 14),
                gridCols = (prefs[colsKey] ?: 7).coerceIn(3, 14),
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
            prefs[intPreferencesKey("cal_${safeKey}_rows")] = profile.gridRows.coerceIn(3, 14)
            prefs[intPreferencesKey("cal_${safeKey}_cols")] = profile.gridCols.coerceIn(3, 14)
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
        context.arrowGuideDataStore.edit { it[Keys.HIGHLIGHT_COLOR] = preset.name }
    }

    suspend fun setGlowIntensity(intensity: Float) {
        context.arrowGuideDataStore.edit { it[Keys.GLOW_INTENSITY] = intensity.coerceIn(0.2f, 1.0f) }
    }

    suspend fun setScanIntervalMs(intervalMs: Long) {
        context.arrowGuideDataStore.edit { it[Keys.SCAN_INTERVAL_MS] = intervalMs.coerceIn(1000L, 1500L) }
    }

    suspend fun setShowStepNumbers(show: Boolean) {
        context.arrowGuideDataStore.edit { it[Keys.SHOW_STEP_NUMBERS] = show }
    }

    suspend fun setShowBlockedOutlines(show: Boolean) {
        context.arrowGuideDataStore.edit { it[Keys.SHOW_BLOCKED_OUTLINES] = show }
    }

    suspend fun setDarkTheme(dark: Boolean) {
        context.arrowGuideDataStore.edit { it[Keys.DARK_THEME] = dark }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.arrowGuideDataStore.edit { it[Keys.ONBOARDING_DONE] = completed }
    }
}
