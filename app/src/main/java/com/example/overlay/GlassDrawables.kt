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
 * Hardware-accelerated Glassmorphism Drawables for the Floating Orb & 2-Tier HUD Popup Deck.
 *
 * Crafts genuine optical frosted-glass aesthetics with:
 * - Translucent multi-stop glass base allowing game board depth to subtly show through
 * - Internal ambient refraction glow orbs tinted with the user's active Color Wheel neon hue
 * - Diagonal upper-left specular light reflection sweep (curved studio glass sheen)
 * - Hairline gradient rim border (bright white specular top-left -> glowing neon bottom-right)
 */
class GlassPanelDrawable(
    private var cornerRadiusPx: Float
) : Drawable() {

    private var accentColor: Int = Color.rgb(16, 232, 138)
    private var secondaryColor: Int = Color.rgb(56, 189, 248)
    private var rimStrokePx: Float = 2.4f

    private val rectF = RectF()
    private val innerRectF = RectF()
    private val sheenPath = Path()
    private val clipPath = Path()

    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val orbTopPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val orbBottomPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val innerBevelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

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
        innerRectF.set(rectF.left + 1.5f, rectF.top + 1.5f, rectF.right - 1.5f, rectF.bottom - 1.5f)

        clipPath.reset()
        clipPath.addRoundRect(rectF, cornerRadiusPx, cornerRadiusPx, Path.Direction.CW)

        // Rich translucent midnight frosted glass base gradient
        basePaint.shader = LinearGradient(
            rectF.left, rectF.top, rectF.right, rectF.bottom,
            intArrayOf(
                Color.argb(214, 30, 41, 62),
                Color.argb(202, 13, 20, 34),
                Color.argb(218, 9, 14, 24)
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )

        // Subtle internal neon refraction orb (top-right)
        val rTop = min(w, h) * 0.72f
        orbTopPaint.shader = RadialGradient(
            rectF.right - w * 0.14f, rectF.top + h * 0.10f, rTop.coerceAtLeast(10f),
            intArrayOf(withAlpha(accentColor, 62), withAlpha(accentColor, 18), Color.TRANSPARENT),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )

        // Secondary cool refraction orb (bottom-left)
        val rBot = min(w, h) * 0.65f
        orbBottomPaint.shader = RadialGradient(
            rectF.left + w * 0.12f, rectF.bottom - h * 0.12f, rBot.coerceAtLeast(10f),
            intArrayOf(withAlpha(secondaryColor, 46), Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )

        // Diagonal glossy glass highlight sweep across the upper corner
        sheenPath.reset()
        sheenPath.moveTo(rectF.left, rectF.top)
        sheenPath.lineTo(rectF.right, rectF.top)
        sheenPath.lineTo(rectF.right, rectF.top + h * 0.18f)
        sheenPath.cubicTo(
            rectF.left + w * 0.62f, rectF.top + h * 0.28f,
            rectF.left + w * 0.28f, rectF.top + h * 0.12f,
            rectF.left, rectF.top + h * 0.34f
        )
        sheenPath.close()

        sheenPaint.shader = LinearGradient(
            rectF.left, rectF.top, rectF.left + w * 0.55f, rectF.top + h * 0.34f,
            intArrayOf(
                Color.argb(46, 255, 255, 255),
                Color.argb(14, 255, 255, 255),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )

        // Crisp specular hairline border: white-frosted top-left -> neon accent bottom-right
        borderPaint.strokeWidth = rimStrokePx
        borderPaint.shader = LinearGradient(
            rectF.left, rectF.top, rectF.right, rectF.bottom,
            intArrayOf(
                Color.argb(175, 255, 255, 255),
                withAlpha(accentColor, 130),
                Color.argb(58, 255, 255, 255),
                withAlpha(accentColor, 195)
            ),
            floatArrayOf(0f, 0.35f, 0.68f, 1f),
            Shader.TileMode.CLAMP
        )

        // Ultra-fine inner white glass bevel
        innerBevelPaint.strokeWidth = 1.2f
        innerBevelPaint.shader = LinearGradient(
            innerRectF.left, innerRectF.top, innerRectF.right, innerRectF.bottom,
            intArrayOf(
                Color.argb(65, 255, 255, 255),
                Color.TRANSPARENT,
                withAlpha(accentColor, 48)
            ),
            floatArrayOf(0f, 0.5f, 1f),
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
        canvas.drawRect(rectF, orbTopPaint)
        canvas.drawRect(rectF, orbBottomPaint)
        canvas.drawPath(sheenPath, sheenPaint)
        canvas.restore()

        canvas.drawRoundRect(innerRectF, cornerRadiusPx - 1f, cornerRadiusPx - 1f, innerBevelPaint)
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
 * 3D Frosted Crystal Glass Floating Orb with glossy specular crescent highlight & neon halo rim.
 */
class GlassOrbDrawable : Drawable() {
    private var accentColor: Int = Color.rgb(16, 232, 138)
    private var rimStrokePx: Float = 4f

    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val innerGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val specPaint = Paint(Paint.ANTI_ALIAS_FLAG)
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

        bodyPaint.shader = RadialGradient(
            cx - radius * 0.25f, cy - radius * 0.28f, radius * 1.35f,
            intArrayOf(
                Color.argb(232, 42, 56, 82),
                Color.argb(220, 14, 21, 35),
                Color.argb(238, 8, 12, 22)
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )

        innerGlowPaint.shader = RadialGradient(
            cx, cy + radius * 0.20f, radius * 0.95f,
            intArrayOf(withAlpha(accentColor, 85), withAlpha(accentColor, 20), Color.TRANSPARENT),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )

        specArcRect.set(
            cx - radius * 0.62f,
            cy - radius * 0.78f,
            cx + radius * 0.62f,
            cy - radius * 0.10f
        )
        specPaint.shader = LinearGradient(
            cx, specArcRect.top, cx, specArcRect.bottom,
            intArrayOf(Color.argb(128, 255, 255, 255), Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )

        borderPaint.strokeWidth = rimStrokePx
        borderPaint.shader = LinearGradient(
            cx - radius, cy - radius, cx + radius, cy + radius,
            intArrayOf(
                Color.argb(215, 255, 255, 255),
                accentColor,
                withAlpha(accentColor, 185),
                Color.argb(220, 255, 255, 255)
            ),
            floatArrayOf(0f, 0.35f, 0.72f, 1f),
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
        canvas.drawCircle(cx, cy, radius, innerGlowPaint)
        canvas.drawOval(specArcRect, specPaint)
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
 * Frosted Glass Pill/Button Drawable with upper specular gloss highlight & crisp hairline glass rim.
 */
class GlassButtonDrawable : Drawable() {
    private var bgColor: Int = Color.argb(115, 255, 255, 255)
    private var borderColor: Int = Color.argb(120, 255, 255, 255)
    private var cornerRadiusPx: Float = 24f
    private var strokePx: Float = 2f
    private var sheenAlpha: Int = 52

    private val rectF = RectF()
    private val sheenRectF = RectF()
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private var shadersDirty = true

    fun updateStyle(
        bgArgb: Int,
        borderArgb: Int,
        cornerPx: Float,
        strokeWidthPx: Float,
        glossAlpha: Int = 52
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
        if (bounds.width() <= 2 || bounds.height() <= 2) return
        val half = strokePx * 0.5f
        rectF.set(bounds.left + half, bounds.top + half, bounds.right - half, bounds.bottom - half)
        sheenRectF.set(rectF.left + 1f, rectF.top + 1f, rectF.right - 1f, rectF.top + rectF.height() * 0.50f)

        bgPaint.color = bgColor
        sheenPaint.shader = LinearGradient(
            sheenRectF.left, sheenRectF.top, sheenRectF.left, sheenRectF.bottom,
            intArrayOf(
                Color.argb(sheenAlpha.coerceIn(0, 120), 255, 255, 255),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )

        val topRim = blendWhite(borderColor, 0.42f)
        borderPaint.strokeWidth = strokePx
        borderPaint.shader = LinearGradient(
            rectF.left, rectF.top, rectF.right, rectF.bottom,
            intArrayOf(topRim, borderColor, withAlpha(borderColor, (Color.alpha(borderColor) * 0.68f).toInt())),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        shadersDirty = false
    }

    override fun draw(canvas: Canvas) {
        if (shadersDirty) rebuildShadersIfNeeded()
        if (rectF.isEmpty) return

        canvas.drawRoundRect(rectF, cornerRadiusPx, cornerRadiusPx, bgPaint)
        if (sheenAlpha > 0) {
            canvas.drawRoundRect(sheenRectF, cornerRadiusPx * 0.85f, cornerRadiusPx * 0.85f, sheenPaint)
        }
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
