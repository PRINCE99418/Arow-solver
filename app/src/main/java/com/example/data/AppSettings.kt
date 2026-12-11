package com.example.data

enum class AppLanguage {
    HINGLISH,
    ENGLISH
}

enum class HighlightMode {
    SHOW_ALL_SAFE,
    NEXT_MOVE,
    FULL_SOLUTION
}

enum class HighlightColorPreset(
    val colorHex: Long,
    val labelEn: String,
    val labelHinglish: String
) {
    EMERALD_NEON(0xFF10E88A, "Emerald Neon", "Chamakta Hara"),
    ELECTRIC_CYAN(0xFF38BDF8, "Electric Cyan", "Neela Glow"),
    SOLAR_AMBER(0xFFFBBF24, "Solar Gold", "Sunehra Peela"),
    MINT_PULSE(0xFF34D399, "Mint Pulse", "Mint Green")
}

data class AppSettings(
    val language: AppLanguage = AppLanguage.HINGLISH,
    val defaultHighlightMode: HighlightMode = HighlightMode.SHOW_ALL_SAFE,
    val highlightColor: HighlightColorPreset = HighlightColorPreset.EMERALD_NEON,
    val glowIntensity: Float = 0.8f,
    val scanIntervalMs: Long = 1200L,
    val showStepNumbers: Boolean = true,
    val showBlockedOutlines: Boolean = false,
    val darkTheme: Boolean = true,
    val hasCompletedOnboarding: Boolean = false
)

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
