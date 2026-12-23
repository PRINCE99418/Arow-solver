package com.example.overlay

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure-Kotlin 6-stage optical neon tube & volumetric ray color generator.
 *
 * Takes any ARGB color from the 360-degree Color Wheel (even muted/normal hues)
 * and deterministically derives physically inspired light-falloff layers:
 * 1. [ambientFogArgb]: ultra-wide faint atmospheric scatter halo
 * 2. [outerBloomArgb]: wide soft optical bloom
 * 3. [innerCoronaArgb]: dense saturated inner corona hugging the tube
 * 4. [deepRimArgb]: rich darker hue rim so glowing tubes stay crisp & 3D on pure white boards
 * 5. [midNeonArgb]: vivid electric neon glass-tube body
 * 6. [hotCoreArgb]: incandescent white-tinted shining plasma core
 * Plus [rayArgb], [rayCoreArgb], [rayTailArgb], and [sparkleArgb] for radiating starburst light rays.
 */
data class NeonTubeColors(
    val baseArgb: Int,
    val outerBloomArgb: Int,
    val midNeonArgb: Int,
    val hotCoreArgb: Int,
    val rayArgb: Int,
    val ambientFogArgb: Int = outerBloomArgb,
    val innerCoronaArgb: Int = outerBloomArgb,
    val deepRimArgb: Int = midNeonArgb,
    val rayCoreArgb: Int = hotCoreArgb,
    val rayTailArgb: Int = outerBloomArgb,
    val sparkleArgb: Int = hotCoreArgb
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
        val neonSat = if (isNeutral) sat else max(sat, 0.90f).coerceAtMost(1.0f)
        val midVal = if (isNeutral) max(value, 0.72f) else max(value, 0.92f).coerceAtMost(1.0f)
        val bloomVal = if (isNeutral) max(value, 0.70f) else max(value, 0.98f).coerceAtMost(1.0f)
        // Richer slightly darker hue rim gives real physical depth on bright white game boards.
        val rimVal = if (isNeutral) (value * 0.48f).coerceIn(0.25f, 0.55f) else (midVal * 0.68f).coerceIn(0.38f, 0.72f)
        val rimSat = if (isNeutral) sat else max(neonSat, 0.94f).coerceAtMost(1.0f)

        val midRgb = hsvToRgb(hue, neonSat, midVal)
        val bloomRgb = hsvToRgb(hue, neonSat, bloomVal)
        val rimRgb = hsvToRgb(hue, rimSat, rimVal)

        // Blend mid neon toward hot crisp white for the shining glass plasma core.
        val coreWhiteMix = (0.54f + 0.22f * g).coerceIn(0.50f, 0.76f)
        val coreR = mixToWhite(midRgb[0], coreWhiteMix)
        val coreG = mixToWhite(midRgb[1], coreWhiteMix)
        val coreB = mixToWhite(midRgb[2], coreWhiteMix)

        // Ultra-bright incandescent needle / starburst tip glint.
        val sparkMix = (0.80f + 0.14f * g).coerceIn(0.78f, 0.94f)
        val sparkR = mixToWhite(midRgb[0], sparkMix)
        val sparkG = mixToWhite(midRgb[1], sparkMix)
        val sparkB = mixToWhite(midRgb[2], sparkMix)

        // Optical inverse-square falloff alphas (fog < outer < corona < mid < core).
        val fogAlpha = (26f + 32f * g).roundToInt().coerceIn(22, 62)
        val outerAlpha = (54f + 56f * g).roundToInt().coerceIn(48, 114)
        val coronaAlpha = (108f + 62f * g).roundToInt().coerceIn(96, 174)
        val rimAlpha = (115f + 55f * g).roundToInt().coerceIn(100, 172)
        val midAlpha = (224f + 31f * g).roundToInt().coerceIn(216, 255)
        val coreAlpha = (238f + 17f * g).roundToInt().coerceIn(230, 255)
        val rayAlpha = (128f + 82f * g).roundToInt().coerceIn(110, 212)
        val rayCoreAlpha = (176f + 64f * g).roundToInt().coerceIn(158, 240)
        val rayTailAlpha = (58f + 62f * g).roundToInt().coerceIn(48, 122)
        val sparkAlpha = (230f + 25f * g).roundToInt().coerceIn(220, 255)

        return NeonTubeColors(
            baseArgb = packArgb(0xFF, r0, g0, b0),
            outerBloomArgb = packArgb(outerAlpha, bloomRgb[0], bloomRgb[1], bloomRgb[2]),
            midNeonArgb = packArgb(midAlpha, midRgb[0], midRgb[1], midRgb[2]),
            hotCoreArgb = packArgb(coreAlpha, coreR, coreG, coreB),
            rayArgb = packArgb(rayAlpha, midRgb[0], midRgb[1], midRgb[2]),
            ambientFogArgb = packArgb(fogAlpha, bloomRgb[0], bloomRgb[1], bloomRgb[2]),
            innerCoronaArgb = packArgb(coronaAlpha, bloomRgb[0], bloomRgb[1], bloomRgb[2]),
            deepRimArgb = packArgb(rimAlpha, rimRgb[0], rimRgb[1], rimRgb[2]),
            rayCoreArgb = packArgb(rayCoreAlpha, coreR, coreG, coreB),
            rayTailArgb = packArgb(rayTailAlpha, bloomRgb[0], bloomRgb[1], bloomRgb[2]),
            sparkleArgb = packArgb(sparkAlpha, sparkR, sparkG, sparkB)
        )
    }

    private fun mixToWhite(channel: Int, mix: Float): Int {
        return (channel + (255 - channel) * mix).roundToInt().coerceIn(0, 255)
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
