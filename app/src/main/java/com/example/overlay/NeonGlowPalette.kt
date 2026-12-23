package com.example.overlay

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure-Kotlin 3-layer ultra-glowing neon tube color generator.
 *
 * Takes any ARGB color from the 360-degree Color Wheel (even normal/muted hues)
 * and deterministically derives:
 * 1. [outerBloomArgb]: wide translucent atmospheric neon halo
 * 2. [midNeonArgb]: vivid, high-visibility electric neon body stroke
 * 3. [hotCoreArgb]: bright white-tinted shining inner neon tube core
 *
 * Designed specifically to pop sharply on pure white Arrow Puzzle boards as well
 * as dark themes, while keeping the exact hue selected by the user.
 */
data class NeonTubeColors(
    val baseArgb: Int,
    val outerBloomArgb: Int,
    val midNeonArgb: Int,
    val hotCoreArgb: Int,
    val rayArgb: Int
)

object NeonGlowPalette {

    fun derive(baseColorArgb: Int, glowIntensity: Float): NeonTubeColors {
        val g = glowIntensity.coerceIn(0.2f, 1.0f)
        val r0 = (baseColorArgb shr 16) and 0xFF
        val g0 = (baseColorArgb shr 8) and 0xFF
        val b0 = baseColorArgb and 0xFF

        // Pure-Kotlin RGB <-> HSV so unit tests run on JVM without Robolectric.
        val hsv = rgbToHsv(r0, g0, b0)
        val hue = hsv[0]
        val sat = hsv[1]
        val value = hsv[2]

        val isNeutral = sat < 0.08f
        val neonSat = if (isNeutral) sat else max(sat, 0.88f).coerceAtMost(1.0f)
        val midVal = if (isNeutral) max(value, 0.72f) else max(value, 0.90f).coerceAtMost(1.0f)
        val bloomVal = if (isNeutral) max(value, 0.68f) else max(value, 0.96f).coerceAtMost(1.0f)

        val midRgb = hsvToRgb(hue, neonSat, midVal)
        val bloomRgb = hsvToRgb(hue, neonSat, bloomVal)

        // Blend mid neon toward hot crisp white for the shining neon-tube core effect.
        val coreWhiteMix = (0.48f + 0.20f * g).coerceIn(0.45f, 0.70f)
        val coreR = (midRgb[0] + (255 - midRgb[0]) * coreWhiteMix).roundToInt().coerceIn(0, 255)
        val coreG = (midRgb[1] + (255 - midRgb[1]) * coreWhiteMix).roundToInt().coerceIn(0, 255)
        val coreB = (midRgb[2] + (255 - midRgb[2]) * coreWhiteMix).roundToInt().coerceIn(0, 255)

        val outerAlpha = (92f + 78f * g).roundToInt().coerceIn(72, 170)
        val midAlpha = (218f + 37f * g).roundToInt().coerceIn(210, 255)
        val coreAlpha = (232f + 23f * g).roundToInt().coerceIn(220, 255)
        val rayAlpha = (120f + 85f * g).roundToInt().coerceIn(100, 210)

        return NeonTubeColors(
            baseArgb = (0xFF shl 24) or (r0 shl 16) or (g0 shl 8) or b0,
            outerBloomArgb = packArgb(outerAlpha, bloomRgb[0], bloomRgb[1], bloomRgb[2]),
            midNeonArgb = packArgb(midAlpha, midRgb[0], midRgb[1], midRgb[2]),
            hotCoreArgb = packArgb(coreAlpha, coreR, coreG, coreB),
            rayArgb = packArgb(rayAlpha, midRgb[0], midRgb[1], midRgb[2])
        )
    }

    fun packArgb(a: Int, r: Int, g: Int, b: Int): Int {
        return ((a.coerceIn(0, 255)) shl 24) or
            ((r.coerceIn(0, 255)) shl 16) or
            ((g.coerceIn(0, 255)) shl 8) or
            (b.coerceIn(0, 255))
    }

    internal fun rgbToHsv(r: Int, g: Int, b: Int): FloatArray {
        val rf = r / 255f
        val gf = g / 255f
        val bf = b / 255f
        val maxC = max(rf, max(gf, bf))
        val minC = min(rf, min(gf, bf))
        val delta = maxC - minC

        val h = when {
            delta <= 1e-5f -> 0f
            maxC == rf -> 60f * (((gf - bf) / delta) % 6f)
            maxC == gf -> 60f * (((bf - rf) / delta) + 2f)
            else -> 60f * (((rf - gf) / delta) + 4f)
        }.let { if (it < 0f) it + 360f else it }

        val s = if (maxC <= 1e-5f) 0f else delta / maxC
        return floatArrayOf(h, s, maxC)
    }

    internal fun hsvToRgb(h: Float, s: Float, v: Float): IntArray {
        val hue = ((h % 360f) + 360f) % 360f
        val c = v * s
        val x = c * (1f - abs((hue / 60f) % 2f - 1f))
        val m = v - c
        val (rf, gf, bf) = when {
            hue < 60f -> Triple(c, x, 0f)
            hue < 120f -> Triple(x, c, 0f)
            hue < 180f -> Triple(0f, c, x)
            hue < 240f -> Triple(0f, x, c)
            hue < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return intArrayOf(
            ((rf + m) * 255f).roundToInt().coerceIn(0, 255),
            ((gf + m) * 255f).roundToInt().coerceIn(0, 255),
            ((bf + m) * 255f).roundToInt().coerceIn(0, 255)
        )
    }
}
