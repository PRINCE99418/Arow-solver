package com.example.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class NeonGlowPaletteTest {

    private fun alpha(argb: Int): Int = (argb ushr 24) and 0xFF
    private fun red(argb: Int): Int = (argb shr 16) and 0xFF
    private fun green(argb: Int): Int = (argb shr 8) and 0xFF
    private fun blue(argb: Int): Int = argb and 0xFF

    private fun luminance(argb: Int): Int {
        return (77 * red(argb) + 150 * green(argb) + 29 * blue(argb)) shr 8
    }

    private fun hueDistance(a: Float, b: Float): Float {
        val diff = abs(a - b) % 360f
        return if (diff > 180f) 360f - diff else diff
    }

    @Test
    fun derive_producesLayeredNeonGlowForNormalAndVividColors() {
        val paletteInputs = listOf(
            0xFF4B8B6F.toInt(), // muted sage green
            0xFF64748B.toInt(), // slate blue-gray
            0xFF2563EB.toInt(), // normal blue
            0xFFEF4444.toInt(), // coral red
            0xFF10E88A.toInt()  // vivid neon emerald
        )

        for (color in paletteInputs) {
            val tube = NeonGlowPalette.derive(color, glowIntensity = 0.8f)

            assertEquals("baseArgb must be opaque", 0xFF, alpha(tube.baseArgb))
            assertTrue(
                "outerBloom alpha (${alpha(tube.outerBloomArgb)}) must be lower than midNeon alpha (${alpha(tube.midNeonArgb)})",
                alpha(tube.outerBloomArgb) < alpha(tube.midNeonArgb)
            )
            assertTrue(
                "hotCore alpha (${alpha(tube.hotCoreArgb)}) must be >= midNeon alpha (${alpha(tube.midNeonArgb)})",
                alpha(tube.hotCoreArgb) >= alpha(tube.midNeonArgb)
            )
            assertTrue(
                "hotCore luminance (${luminance(tube.hotCoreArgb)}) must be brighter than midNeon luminance (${luminance(tube.midNeonArgb)})",
                luminance(tube.hotCoreArgb) > luminance(tube.midNeonArgb)
            )
            assertTrue(
                "rayArgb alpha (${alpha(tube.rayArgb)}) must stay within translucent bounds",
                alpha(tube.rayArgb) in 100..212
            )
            assertTrue(
                "ambientFog alpha (${alpha(tube.ambientFogArgb)}) must be lower than outerBloom alpha (${alpha(tube.outerBloomArgb)})",
                alpha(tube.ambientFogArgb) < alpha(tube.outerBloomArgb)
            )
            assertTrue(
                "innerCorona alpha (${alpha(tube.innerCoronaArgb)}) must sit between outerBloom and midNeon",
                alpha(tube.outerBloomArgb) < alpha(tube.innerCoronaArgb) &&
                    alpha(tube.innerCoronaArgb) < alpha(tube.midNeonArgb)
            )
            assertTrue(
                "deepRim luminance (${luminance(tube.deepRimArgb)}) must be darker than midNeon luminance (${luminance(tube.midNeonArgb)}) for 3D contrast on white boards",
                luminance(tube.deepRimArgb) < luminance(tube.midNeonArgb)
            )
            assertTrue(
                "sparkle luminance (${luminance(tube.sparkleArgb)}) must be brighter than hotCore luminance (${luminance(tube.hotCoreArgb)})",
                luminance(tube.sparkleArgb) > luminance(tube.hotCoreArgb)
            )
            assertTrue(
                "rayCore alpha (${alpha(tube.rayCoreArgb)}) must exceed rayTail alpha (${alpha(tube.rayTailArgb)})",
                alpha(tube.rayCoreArgb) > alpha(tube.rayTailArgb)
            )
        }
    }

    @Test
    fun derive_preservesSelectedHueWithinTolerance() {
        val chromaticInputs = listOf(
            0xFF4B8B6F.toInt(),
            0xFF2563EB.toInt(),
            0xFFEF4444.toInt(),
            0xFFF59E0B.toInt(),
            0xFFA855F7.toInt()
        )

        for (color in chromaticInputs) {
            val inputHue = NeonGlowPalette.rgbToHsv(red(color), green(color), blue(color))[0]
            val tube = NeonGlowPalette.derive(color, glowIntensity = 0.75f)
            val midHue = NeonGlowPalette.rgbToHsv(
                red(tube.midNeonArgb),
                green(tube.midNeonArgb),
                blue(tube.midNeonArgb)
            )[0]

            assertTrue(
                "Expected hue $inputHue to stay close to $midHue",
                hueDistance(inputHue, midHue) <= 3.5f
            )
        }
    }

    @Test
    fun derive_boostsGlowAlphaWithIntensity() {
        val low = NeonGlowPalette.derive(0xFF00E5FF.toInt(), glowIntensity = 0.2f)
        val high = NeonGlowPalette.derive(0xFF00E5FF.toInt(), glowIntensity = 1.0f)

        assertTrue(alpha(high.outerBloomArgb) > alpha(low.outerBloomArgb))
        assertTrue(alpha(high.midNeonArgb) > alpha(low.midNeonArgb))
        assertTrue(alpha(high.hotCoreArgb) > alpha(low.hotCoreArgb))
        assertTrue(alpha(high.rayArgb) > alpha(low.rayArgb))
        assertTrue(luminance(high.hotCoreArgb) > luminance(low.hotCoreArgb))
    }

    @Test
    fun derive_handlesNeutralAndClampedIntensityCleanly() {
        val neutral = NeonGlowPalette.derive(0xFF808080.toInt(), glowIntensity = 5.0f)
        val clampedHigh = NeonGlowPalette.derive(0xFF808080.toInt(), glowIntensity = 1.0f)
        assertEquals(clampedHigh, neutral)
        assertTrue(luminance(neutral.hotCoreArgb) > luminance(neutral.midNeonArgb))

        val tooLow = NeonGlowPalette.derive(0xFF22C55E.toInt(), glowIntensity = -2.0f)
        val clampedLow = NeonGlowPalette.derive(0xFF22C55E.toInt(), glowIntensity = 0.2f)
        assertEquals(clampedLow, tooLow)
    }
}
