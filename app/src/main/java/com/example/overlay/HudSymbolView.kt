package com.example.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View

/**
 * Custom-designed vector symbol renderer for the Floating Assistant HUD.
 * Draws razor-sharp geometric Canvas icons at any screen density — zero emojis used anywhere!
 */
class HudSymbolView(context: Context) : View(context) {

    enum class Symbol {
        ARROW_GUIDE,
        CLOSE_X,
        PAUSE_BARS,
        SCAN_RETICLE,
        TURBO_BOLT,
        EYE_ON,
        EYE_OFF,
        SYNC_RING,
        AUTO_PLAY,
        EMERGENCY_STOP,
        COLOR_RING
    }

    private var symbol: Symbol = Symbol.ARROW_GUIDE
    private var tintColor: Int = Color.WHITE

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val path = Path()
    private val rectF = RectF()

    fun setSymbol(newSymbol: Symbol, color: Int) {
        if (symbol != newSymbol || tintColor != color) {
            symbol = newSymbol
            tintColor = color
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val s = minOf(w, h)
        val cx = w * 0.5f
        val cy = h * 0.5f
        val pad = s * 0.14f
        val r = (s * 0.5f) - pad

        strokePaint.color = tintColor
        strokePaint.strokeWidth = (s * 0.115f).coerceAtLeast(2.2f)
        fillPaint.color = tintColor
        path.reset()

        when (symbol) {
            Symbol.ARROW_GUIDE -> {
                // Sleek directional chevron arrow
                path.moveTo(cx - r * 0.72f, cy - r * 0.68f)
                path.lineTo(cx + r * 0.85f, cy)
                path.lineTo(cx - r * 0.72f, cy + r * 0.68f)
                path.lineTo(cx - r * 0.30f, cy)
                path.close()
                canvas.drawPath(path, fillPaint)
            }

            Symbol.CLOSE_X -> {
                val d = r * 0.68f
                canvas.drawLine(cx - d, cy - d, cx + d, cy + d, strokePaint)
                canvas.drawLine(cx + d, cy - d, cx - d, cy + d, strokePaint)
            }

            Symbol.PAUSE_BARS -> {
                val barW = r * 0.42f
                val barH = r * 1.35f
                val gap = r * 0.24f
                rectF.set(cx - gap - barW, cy - barH * 0.5f, cx - gap, cy + barH * 0.5f)
                canvas.drawRoundRect(rectF, barW * 0.45f, barW * 0.45f, fillPaint)
                rectF.set(cx + gap, cy - barH * 0.5f, cx + gap + barW, cy + barH * 0.5f)
                canvas.drawRoundRect(rectF, barW * 0.45f, barW * 0.45f, fillPaint)
            }

            Symbol.SCAN_RETICLE -> {
                // Four viewfinder corners + center dot
                val left = cx - r
                val top = cy - r
                val right = cx + r
                val bottom = cy + r
                val arm = r * 0.58f
                // Top-left
                path.moveTo(left, top + arm); path.lineTo(left, top); path.lineTo(left + arm, top)
                // Top-right
                path.moveTo(right - arm, top); path.lineTo(right, top); path.lineTo(right, top + arm)
                // Bottom-right
                path.moveTo(right, bottom - arm); path.lineTo(right, bottom); path.lineTo(right - arm, bottom)
                // Bottom-left
                path.moveTo(left + arm, bottom); path.lineTo(left, bottom); path.lineTo(left, bottom - arm)
                canvas.drawPath(path, strokePaint)
                canvas.drawCircle(cx, cy, r * 0.22f, fillPaint)
            }

            Symbol.TURBO_BOLT -> {
                // Sharp high-speed lightning bolt
                path.moveTo(cx + r * 0.16f, cy - r * 0.96f)
                path.lineTo(cx - r * 0.66f, cy + r * 0.08f)
                path.lineTo(cx - r * 0.04f, cy + r * 0.08f)
                path.lineTo(cx - r * 0.20f, cy + r * 0.96f)
                path.lineTo(cx + r * 0.66f, cy - r * 0.10f)
                path.lineTo(cx + r * 0.05f, cy - r * 0.10f)
                path.close()
                canvas.drawPath(path, fillPaint)
            }

            Symbol.EYE_ON -> {
                // Crisp almond eye outline + solid iris dot
                path.moveTo(cx - r, cy)
                path.quadTo(cx, cy - r * 0.98f, cx + r, cy)
                path.quadTo(cx, cy + r * 0.98f, cx - r, cy)
                path.close()
                canvas.drawPath(path, strokePaint)
                canvas.drawCircle(cx, cy, r * 0.30f, fillPaint)
            }

            Symbol.EYE_OFF -> {
                path.moveTo(cx - r, cy)
                path.quadTo(cx, cy - r * 0.92f, cx + r, cy)
                path.quadTo(cx, cy + r * 0.92f, cx - r, cy)
                path.close()
                canvas.drawPath(path, strokePaint)
                canvas.drawLine(cx - r * 0.85f, cy + r * 0.78f, cx + r * 0.85f, cy - r * 0.78f, strokePaint)
            }

            Symbol.SYNC_RING -> {
                // Dual directional radar refresh arcs
                val arcR = r * 0.86f
                rectF.set(cx - arcR, cy - arcR, cx + arcR, cy + arcR)
                canvas.drawArc(rectF, -55f, 130f, false, strokePaint)
                canvas.drawArc(rectF, 125f, 130f, false, strokePaint)
                // Small arrowheads on ends
                canvas.drawCircle(cx + arcR * 0.56f, cy - arcR * 0.72f, strokePaint.strokeWidth * 0.65f, fillPaint)
                canvas.drawCircle(cx - arcR * 0.56f, cy + arcR * 0.72f, strokePaint.strokeWidth * 0.65f, fillPaint)
            }

            Symbol.AUTO_PLAY -> {
                // Precision tap target ring + play triangle inside
                canvas.drawCircle(cx, cy, r * 0.92f, strokePaint)
                path.moveTo(cx - r * 0.24f, cy - r * 0.42f)
                path.lineTo(cx + r * 0.44f, cy)
                path.lineTo(cx - r * 0.24f, cy + r * 0.42f)
                path.close()
                canvas.drawPath(path, fillPaint)
            }

            Symbol.EMERGENCY_STOP -> {
                // Octagonal stop frame with solid square core
                val sq = r * 0.78f
                rectF.set(cx - sq, cy - sq, cx + sq, cy + sq)
                canvas.drawRoundRect(rectF, r * 0.22f, r * 0.22f, fillPaint)
            }

            Symbol.COLOR_RING -> {
                // Outer ring + 3 chromatic accent nodes
                canvas.drawCircle(cx, cy, r * 0.82f, strokePaint)
                canvas.drawCircle(cx, cy - r * 0.34f, r * 0.20f, fillPaint)
                canvas.drawCircle(cx - r * 0.32f, cy + r * 0.24f, r * 0.20f, fillPaint)
                canvas.drawCircle(cx + r * 0.32f, cy + r * 0.24f, r * 0.20f, fillPaint)
            }
        }
    }
}
