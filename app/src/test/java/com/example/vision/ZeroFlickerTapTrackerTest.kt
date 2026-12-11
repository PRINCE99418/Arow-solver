package com.example.vision

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ZeroFlickerTapTrackerTest {

    @Test
    fun translucentBlendPreservesStrongSignalAcrossAllColorWheelHues() {
        val tracker = ZeroFlickerTapTracker()
        val darkArrowColor = 0xFF19243C.toInt()
        val whiteBgColor = 0xFFFFFFFF.toInt()

        val testColors = listOf(
            0xFF10E88A.toInt(), // Emerald Neon
            0xFF38BDF8.toInt(), // Electric Cyan
            0xFFF43F5E.toInt(), // Hot Magenta
            0xFFFBBF24.toInt(), // Solar Gold
            0xFFA855F7.toInt(), // Royal Violet
            0xFFFF0000.toInt(), // Pure Red
            0xFF0000FF.toInt(), // Pure Blue
            0xFFFFFFFF.toInt()  // Pure White
        )

        for (overlayColor in testColors) {
            val presentComposite = tracker.blendOver(
                fgArgb = overlayColor,
                bgArgb = darkArrowColor,
                alpha = ZeroFlickerTapTracker.PRIMARY_OVERLAY_ALPHA
            )
            val goneComposite = tracker.blendOver(
                fgArgb = overlayColor,
                bgArgb = whiteBgColor,
                alpha = ZeroFlickerTapTracker.PRIMARY_OVERLAY_ALPHA
            )

            val dr = abs(((presentComposite shr 16) and 0xFF) - ((goneComposite shr 16) and 0xFF))
            val dg = abs(((presentComposite shr 8) and 0xFF) - ((goneComposite shr 8) and 0xFF))
            val db = abs((presentComposite and 0xFF) - (goneComposite and 0xFF))
            val manhattanDist = dr + dg + db

            assertTrue(
                "Expected strong Manhattan RGB separation >= 150 for overlay color ${Integer.toHexString(overlayColor)}, got $manhattanDist",
                manhattanDist >= 150
            )
        }
    }
}
