package com.example.data

enum class AppLanguage {
    HINGLISH,
    ENGLISH
}

enum class HighlightMode {
    SHOW_ALL_SAFE,
    NEXT_MOVE,
    BEST_UNBLOCKER,
    CHAIN_PREVIEW,
    FULL_SOLUTION
}

enum class HighlightColorPreset(
    val colorHex: Long,
    val labelEn: String,
    val labelHinglish: String
) {
    EMERALD_NEON(0xFF10E88A, "Emerald", "Hara Glow"),
    ELECTRIC_CYAN(0xFF38BDF8, "Cyan", "Neela Glow"),
    HOT_MAGENTA(0xFFF43F5E, "Neon Pink", "Gulabi"),
    SOLAR_AMBER(0xFFFBBF24, "Solar Gold", "Gold"),
    ROYAL_VIOLET(0xFFA855F7, "Violet", "Purple")
}

data class AppSettings(
    val language: AppLanguage = AppLanguage.HINGLISH,
    val defaultHighlightMode: HighlightMode = HighlightMode.SHOW_ALL_SAFE,
    val highlightColor: HighlightColorPreset = HighlightColorPreset.EMERALD_NEON,
    /** Custom ARGB color selected from the 360-degree color wheel (always used as active overlay color). */
    val customHighlightColorArgb: Long = HighlightColorPreset.EMERALD_NEON.colorHex,
    val glowIntensity: Float = 0.85f,
    /** Zero-flicker Auto-Scan polling interval in ms (80ms - 1000ms, default 100ms for 3x faster offline tracking). */
    val scanIntervalMs: Long = 100L,
    /** Safe Auto-Tap delay between verified arrow taps in ms (60ms - 600ms, default 90ms for 3x faster offline auto-play). */
    val autoTapDelayMs: Long = 90L,
    val showStepNumbers: Boolean = true,
    val showBlockedOutlines: Boolean = false,
    val showExitPaths: Boolean = false,
    val shakeToStopEnabled: Boolean = true,
    val hapticFeedbackEnabled: Boolean = true,
    val stealthMiniOrbEnabled: Boolean = false,
    val darkTheme: Boolean = true,
    val hasCompletedOnboarding: Boolean = false,
    /** Optional fine X/Y pixel nudge for MIUI/HyperOS cutout or theme alignment edge cases (-24..24 px). */
    val overlayOffsetXPx: Int = 0,
    val overlayOffsetYPx: Int = 0
) {
    val activeHighlightColorInt: Int get() = customHighlightColorArgb.toInt()
}

data class CalibrationProfile(
    val resolutionKey: String,
    val leftFrac: Float = 0.06f,
    val topFrac: Float = 0.19f,
    val rightFrac: Float = 0.94f,
    val bottomFrac: Float = 0.80f,
    val gridRows: Int = 7,
    val gridCols: Int = 7,
    val useManualCrop: Boolean = false
)

data class SpeedrunStats(
    val levelsCleared: Int = 0,
    val totalArrowsCleared: Int = 0,
    val bestClearTimeMs: Long = 0L,
    val lastClearTimeMs: Long = 0L,
    val peakArrowsPerSec: Float = 0f
)
