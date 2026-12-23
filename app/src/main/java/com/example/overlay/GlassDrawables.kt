package com.example.overlay

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import kotlin.math.min

/**
 * Hardware-accelerated optical Liquid Glassmorphism Drawables for the Floating Orb
 * & 2-Tier HUD Popup Menu.
 *
 * Emulates curved iOS 26 / VisionOS liquid crystal lenses:
 * - Crystal-clear low-opacity smoky body so live board depth refracts visibly through
 * - Smooth curved meniscus liquid dome sheen along the upper ~42% + crisp top hair catchlight
 * - Concave inner Fresnel bevel
 * - Chromatic iridescent rim border (specular white -> electric cyan -> violet -> accent -> white)
 * - Soft bottom caustic refraction bounce glow where light exits the lens
 */
class GlassPanelDrawable(
    private var cornerRadiusPx: Float
) : Drawable() {

    private var accentColor: Int = Color.rgb(16, 232, 138)
    private val cyanRefraction: Int = Color.rgb(56, 208, 255)
    private val violetRefraction: Int = Color.rgb(167, 139, 250)
    private var rimStrokePx: Float = 2.6f

    private val rectF = RectF()
    private val innerRectF = RectF()
    private val topEdgeRectF = RectF()
    private val domeRectF = RectF()
    private val clipPath = Path()

    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val depthTopPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val depthBottomPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val domePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val causticPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val topCatchPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val innerBevelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    private var shadersDirty = true

    fun updateStyle(accentArgb: Int, cornerPx: Float, strokePx: Float) {
        if (accentColor != accentArgb || cornerRadiusPx != cornerPx || rimStrokePx != strokePx) {
            accentColor = accentArgb
            cornerRadiusPx = cornerPx
            rimStrokePx = strokePx
            shadersDirty = true
            invalidateSelf()
        }
    }

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        shadersDirty = true
    }

    private fun rebuildShadersIfNeeded() {
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        if (w <= 2f || h <= 2f) return

        val half = rimStrokePx * 0.5f
        rectF.set(bounds.left + half, bounds.top + half, bounds.right - half, bounds.bottom - half)
        innerRectF.set(rectF.left + 1.8f, rectF.top + 1.8f, rectF.right - 1.8f, rectF.bottom - 1.8f)

        clipPath.reset()
        clipPath.addRoundRect(rectF, cornerRadiusPx, cornerRadiusPx, Path.Direction.CW)

        // Crystal-clear low-opacity smoky liquid lens body
        basePaint.shader = LinearGradient(
            rectF.left, rectF.top, rectF.right, rectF.bottom,
            intArrayOf(
                Color.argb(176, 38, 52, 78),
                Color.argb(150, 15, 24, 42),
                Color.argb(174, 10, 17, 32)
            ),
            floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP
        )

        // Chromatic cyan-to-accent lens dispersion pockets inside the glass
        val rTop = min(w, h) * 0.85f
        depthTopPaint.shader = RadialGradient(
            rectF.left + w * 0.16f, rectF.top + h * 0.12f, rTop.coerceAtLeast(14f),
            intArrayOf(withAlpha(cyanRefraction, 58), withAlpha(violetRefraction, 20), Color.TRANSPARENT),
            floatArrayOf(0f, 0.46f, 1f),
            Shader.TileMode.CLAMP
        )

        val rBot = min(w, h) * 0.78f
        depthBottomPaint.shader = RadialGradient(
            rectF.right - w * 0.16f, rectF.bottom - h * 0.10f, rBot.coerceAtLeast(14f),
            intArrayOf(withAlpha(accentColor, 62), withAlpha(violetRefraction, 18), Color.TRANSPARENT),
            floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP
        )

        // Smooth curved liquid meniscus dome across upper ~42%
        domeRectF.set(
            rectF.left - w * 0.14f,
            rectF.top - h * 0.34f,
            rectF.right + w * 0.14f,
            rectF.top + h * 0.44f
        )
        domePaint.shader = LinearGradient(
            rectF.centerX(), rectF.top, rectF.centerX(), rectF.top + h * 0.44f,
            intArrayOf(
                Color.argb(102, 255, 255, 255),
                Color.argb(42, 224, 246, 255),
                Color.argb(10, 255, 255, 255),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.34f, 0.72f, 1f),
            Shader.TileMode.CLAMP
        )

        // Bottom caustic light exit pool (signature liquid glass optics)
        causticPaint.shader = RadialGradient(
            rectF.centerX(), rectF.bottom + h * 0.08f, w * 0.56f,
            intArrayOf(
                Color.argb(66, 255, 255, 255),
                withAlpha(accentColor, 46),
                withAlpha(cyanRefraction, 20),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.34f, 0.68f, 1f),
            Shader.TileMode.CLAMP
        )

        // Crisp upper liquid-edge specular hair catchlight
        topEdgeRectF.set(rectF.left + 2f, rectF.top + 1.2f, rectF.right - 2f, rectF.top + cornerRadiusPx * 1.4f)
        topCatchPaint.strokeWidth = 2.0f
        topCatchPaint.shader = LinearGradient(
            rectF.left, rectF.top, rectF.right, rectF.top,
            intArrayOf(
                Color.TRANSPARENT,
                Color.argb(215, 255, 255, 255),
                Color.argb(190, 210, 245, 255),
                Color.TRANSPARENT
            ),
            floatArrayOf(0.06f, 0.32f, 0.68f, 0.94f),
            Shader.TileMode.CLAMP
        )

        // Inner concave Fresnel bevel
        innerBevelPaint.strokeWidth = 1.6f
        innerBevelPaint.shader = LinearGradient(
            innerRectF.left, innerRectF.top, innerRectF.right, innerRectF.bottom,
            intArrayOf(
                Color.argb(115, 255, 255, 255),
                Color.argb(26, 255, 255, 255),
                withAlpha(cyanRefraction, 44),
                withAlpha(accentColor, 82)
            ),
            floatArrayOf(0f, 0.38f, 0.72f, 1f),
            Shader.TileMode.CLAMP
        )

        // Chromatic iridescent Fresnel rim border
        borderPaint.strokeWidth = rimStrokePx
        borderPaint.shader = LinearGradient(
            rectF.left, rectF.top, rectF.right, rectF.bottom,
            intArrayOf(
                Color.argb(235, 255, 255, 255),
                withAlpha(cyanRefraction, 205),
                withAlpha(violetRefraction, 175),
                withAlpha(accentColor, 210),
                Color.argb(225, 255, 255, 255)
            ),
            floatArrayOf(0f, 0.25f, 0.52f, 0.78f, 1f),
            Shader.TileMode.CLAMP
        )

        shadersDirty = false
    }

    override fun draw(canvas: Canvas) {
        if (shadersDirty) rebuildShadersIfNeeded()
        if (rectF.isEmpty) return

        canvas.save()
        canvas.clipPath(clipPath)
        canvas.drawRect(rectF, basePaint)
        canvas.drawRect(rectF, depthTopPaint)
        canvas.drawRect(rectF, depthBottomPaint)
        canvas.drawOval(domeRectF, domePaint)
        canvas.drawRect(rectF, causticPaint)
        canvas.restore()

        canvas.drawRoundRect(innerRectF, (cornerRadiusPx - 1.5f).coerceAtLeast(1f), (cornerRadiusPx - 1.5f).coerceAtLeast(1f), innerBevelPaint)
        canvas.drawLine(
            rectF.left + cornerRadiusPx * 0.65f,
            rectF.top + 1.8f,
            rectF.right - cornerRadiusPx * 0.65f,
            rectF.top + 1.8f,
            topCatchPaint
        )
        canvas.drawRoundRect(rectF, cornerRadiusPx, cornerRadiusPx, borderPaint)
    }

    override fun setAlpha(alpha: Int) {
        basePaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        basePaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/**
 * 3D Optical Liquid-Glass Droplet Orb with curved meniscus dome sheen, chromatic iridescent
 * Fresnel rim, and lower caustic bounce highlight.
 */
class GlassOrbDrawable : Drawable() {
    private var accentColor: Int = Color.rgb(16, 232, 138)
    private val cyanRefraction: Int = Color.rgb(56, 208, 255)
    private val violetRefraction: Int = Color.rgb(167, 139, 250)
    private var rimStrokePx: Float = 4.2f

    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val causticPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val innerFresnelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val specDomePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glintDotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val specArcRect = RectF()
    private var shadersDirty = true

    fun updateStyle(accentArgb: Int, strokePx: Float) {
        if (accentColor != accentArgb || rimStrokePx != strokePx) {
            accentColor = accentArgb
            rimStrokePx = strokePx
            shadersDirty = true
            invalidateSelf()
        }
    }

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        shadersDirty = true
    }

    private fun rebuildShadersIfNeeded() {
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        if (w <= 2f || h <= 2f) return
        val cx = bounds.exactCenterX()
        val cy = bounds.exactCenterY()
        val radius = (min(w, h) * 0.5f) - rimStrokePx * 0.5f

        // Crystal droplet body
        bodyPaint.shader = RadialGradient(
            cx - radius * 0.24f, cy - radius * 0.28f, radius * 1.38f,
            intArrayOf(
                Color.argb(196, 62, 84, 118),
                Color.argb(166, 18, 28, 48),
                Color.argb(206, 9, 15, 28)
            ),
            floatArrayOf(0f, 0.54f, 1f),
            Shader.TileMode.CLAMP
        )

        // Lower caustic refraction pool
        causticPaint.shader = RadialGradient(
            cx, cy + radius * 0.42f, radius * 0.85f,
            intArrayOf(
                Color.argb(105, 255, 255, 255),
                withAlpha(accentColor, 110),
                withAlpha(cyanRefraction, 38),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.36f, 0.70f, 1f),
            Shader.TileMode.CLAMP
        )

        // Curved upper meniscus dome sheen
        specArcRect.set(
            cx - radius * 0.70f,
            cy - radius * 0.86f,
            cx + radius * 0.70f,
            cy - radius * 0.04f
        )
        specDomePaint.shader = LinearGradient(
            cx, specArcRect.top, cx, specArcRect.bottom,
            intArrayOf(
                Color.argb(175, 255, 255, 255),
                Color.argb(58, 224, 248, 255),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP
        )

        // Tiny bright liquid droplet catchlight dot
        glintDotPaint.color = Color.argb(225, 255, 255, 255)

        // Inner concave Fresnel bevel
        innerFresnelPaint.strokeWidth = 2.0f
        innerFresnelPaint.shader = LinearGradient(
            cx - radius, cy - radius, cx + radius, cy + radius,
            intArrayOf(
                Color.argb(145, 255, 255, 255),
                Color.TRANSPARENT,
                withAlpha(accentColor, 95)
            ),
            floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP
        )

        // Iridescent white -> cyan -> violet -> accent -> white border
        borderPaint.strokeWidth = rimStrokePx
        borderPaint.shader = LinearGradient(
            cx - radius, cy - radius, cx + radius, cy + radius,
            intArrayOf(
                Color.argb(245, 255, 255, 255),
                withAlpha(cyanRefraction, 220),
                withAlpha(violetRefraction, 195),
                accentColor,
                Color.argb(235, 255, 255, 255)
            ),
            floatArrayOf(0f, 0.25f, 0.50f, 0.76f, 1f),
            Shader.TileMode.CLAMP
        )
        shadersDirty = false
    }

    override fun draw(canvas: Canvas) {
        if (shadersDirty) rebuildShadersIfNeeded()
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        if (w <= 2f || h <= 2f) return
        val cx = bounds.exactCenterX()
        val cy = bounds.exactCenterY()
        val radius = (min(w, h) * 0.5f) - rimStrokePx * 0.5f

        canvas.drawCircle(cx, cy, radius, bodyPaint)
        canvas.drawCircle(cx, cy, radius, causticPaint)
        canvas.drawOval(specArcRect, specDomePaint)
        canvas.drawCircle(cx - radius * 0.34f, cy - radius * 0.46f, radius * 0.085f, glintDotPaint)
        canvas.drawCircle(cx, cy, (radius - 2f).coerceAtLeast(1f), innerFresnelPaint)
        canvas.drawCircle(cx, cy, radius, borderPaint)
    }

    override fun setAlpha(alpha: Int) {
        bodyPaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        bodyPaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/**
 * Optical Liquid-Glass Pill/Button Drawable with curved meniscus upper sheen, lower caustic
 * catchlight, and iridescent specular rim border.
 */
class GlassButtonDrawable : Drawable() {
    private var bgColor: Int = Color.argb(92, 255, 255, 255)
    private var borderColor: Int = Color.argb(155, 255, 255, 255)
    private var cornerRadiusPx: Float = 24f
    private var strokePx: Float = 2.2f
    private var sheenAlpha: Int = 78

    private val rectF = RectF()
    private val domeRectF = RectF()
    private val clipPath = Path()
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val domePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val causticPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private var shadersDirty = true

    fun updateStyle(
        bgArgb: Int,
        borderArgb: Int,
        cornerPx: Float,
        strokeWidthPx: Float,
        glossAlpha: Int = 78
    ) {
        if (bgColor != bgArgb || borderColor != borderArgb ||
            cornerRadiusPx != cornerPx || strokePx != strokeWidthPx || sheenAlpha != glossAlpha
        ) {
            bgColor = bgArgb
            borderColor = borderArgb
            cornerRadiusPx = cornerPx
            strokePx = strokeWidthPx
            sheenAlpha = glossAlpha
            shadersDirty = true
            invalidateSelf()
        }
    }

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        shadersDirty = true
    }

    private fun rebuildShadersIfNeeded() {
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        if (w <= 2f || h <= 2f) return
        val half = strokePx * 0.5f
        rectF.set(bounds.left + half, bounds.top + half, bounds.right - half, bounds.bottom - half)

        clipPath.reset()
        clipPath.addRoundRect(rectF, cornerRadiusPx, cornerRadiusPx, Path.Direction.CW)

        bgPaint.color = bgColor

        // Curved meniscus gloss cap across top ~54%
        domeRectF.set(
            rectF.left - w * 0.08f,
            rectF.top - h * 0.35f,
            rectF.right + w * 0.08f,
            rectF.top + h * 0.54f
        )
        domePaint.shader = LinearGradient(
            rectF.centerX(), rectF.top, rectF.centerX(), rectF.top + h * 0.54f,
            intArrayOf(
                Color.argb((sheenAlpha * 1.25f).toInt().coerceIn(0, 165), 255, 255, 255),
                Color.argb((sheenAlpha * 0.35f).toInt().coerceIn(0, 80), 220, 246, 255),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )

        // Soft bottom caustic exit sheen
        causticPaint.shader = RadialGradient(
            rectF.centerX(), rectF.bottom + h * 0.12f, w * 0.52f,
            intArrayOf(Color.argb((sheenAlpha * 0.60f).toInt().coerceIn(0, 90), 255, 255, 255), Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )

        val topRim = blendWhite(borderColor, 0.62f)
        val cyanEdge = Color.argb(Color.alpha(borderColor).coerceIn(80, 220), 125, 222, 255)
        borderPaint.strokeWidth = strokePx
        borderPaint.shader = LinearGradient(
            rectF.left, rectF.top, rectF.right, rectF.bottom,
            intArrayOf(
                topRim,
                cyanEdge,
                borderColor,
                blendWhite(borderColor, 0.45f)
            ),
            floatArrayOf(0f, 0.32f, 0.72f, 1f),
            Shader.TileMode.CLAMP
        )
        shadersDirty = false
    }

    override fun draw(canvas: Canvas) {
        if (shadersDirty) rebuildShadersIfNeeded()
        if (rectF.isEmpty) return

        canvas.save()
        canvas.clipPath(clipPath)
        canvas.drawRect(rectF, bgPaint)
        if (sheenAlpha > 0) {
            canvas.drawOval(domeRectF, domePaint)
            canvas.drawRect(rectF, causticPaint)
        }
        canvas.restore()
        canvas.drawRoundRect(rectF, cornerRadiusPx, cornerRadiusPx, borderPaint)
    }

    override fun setAlpha(alpha: Int) {
        bgPaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        bgPaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

private fun withAlpha(color: Int, alpha: Int): Int {
    return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
}

private fun blendWhite(color: Int, amount: Float): Int {
    val a = Color.alpha(color)
    val r = (Color.red(color) + (255 - Color.red(color)) * amount).toInt().coerceIn(0, 255)
    val g = (Color.green(color) + (255 - Color.green(color)) * amount).toInt().coerceIn(0, 255)
    val b = (Color.blue(color) + (255 - Color.blue(color)) * amount).toInt().coerceIn(0, 255)
    return Color.argb(a, r, g, b)
}
