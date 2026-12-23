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
        COLOR_RING,
        TIMER_CLOCK,
        KEY_SNIPER,
        CHAIN_LINK,
        XRAY_BEAM,
        WAVE_BURST,
        CHAIN_STEPS,
        GHOST_ORB,
        CHEVRON_DOWN,
        CHEVRON_UP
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

            Symbol.TIMER_CLOCK -> {
                // Stopwatch dial + top crown + crisp angled hands
                val dialCy = cy + r * 0.08f
                val dialR = r * 0.78f
                canvas.drawCircle(cx, dialCy, dialR, strokePaint)
                canvas.drawLine(cx - r * 0.28f, cy - r * 0.92f, cx + r * 0.28f, cy - r * 0.92f, strokePaint)
                canvas.drawLine(cx, dialCy, cx, dialCy - dialR * 0.56f, strokePaint)
                canvas.drawLine(cx, dialCy, cx + dialR * 0.44f, dialCy + dialR * 0.20f, strokePaint)
            }

            Symbol.KEY_SNIPER -> {
                // Precision sniper crosshair + target dot
                val ringR = r * 0.68f
                canvas.drawCircle(cx, cy, ringR, strokePaint)
                canvas.drawLine(cx, cy - r, cx, cy - ringR * 0.55f, strokePaint)
                canvas.drawLine(cx, cy + ringR * 0.55f, cx, cy + r, strokePaint)
                canvas.drawLine(cx - r, cy, cx - ringR * 0.55f, cy, strokePaint)
                canvas.drawLine(cx + ringR * 0.55f, cy, cx + r, cy, strokePaint)
                canvas.drawCircle(cx, cy, r * 0.20f, fillPaint)
            }

            Symbol.CHAIN_LINK -> {
                // Two interlocking horizontal chain links
                val linkW = r * 0.98f
                val linkH = r * 0.56f
                rectF.set(cx - r * 0.96f, cy - linkH * 0.5f, cx + r * 0.06f, cy + linkH * 0.5f)
                canvas.drawRoundRect(rectF, linkH * 0.5f, linkH * 0.5f, strokePaint)
                rectF.set(cx - r * 0.06f, cy - linkH * 0.5f, cx + r * 0.96f, cy + linkH * 0.5f)
                canvas.drawRoundRect(rectF, linkH * 0.5f, linkH * 0.5f, strokePaint)
                if (linkW > 0f) {
                    canvas.drawLine(cx - r * 0.22f, cy, cx + r * 0.22f, cy, strokePaint)
                }
            }

            Symbol.XRAY_BEAM -> {
                // Origin emitter dot + 3 laser trajectory rays
                val ox = cx - r * 0.72f
                canvas.drawCircle(ox, cy, r * 0.26f, fillPaint)
                canvas.drawLine(ox + r * 0.24f, cy, cx + r * 0.88f, cy, strokePaint)
                canvas.drawLine(ox + r * 0.22f, cy - r * 0.14f, cx + r * 0.76f, cy - r * 0.66f, strokePaint)
                canvas.drawLine(ox + r * 0.22f, cy + r * 0.14f, cx + r * 0.76f, cy + r * 0.66f, strokePaint)
            }

            Symbol.WAVE_BURST -> {
                // Double directional wave shock arcs + core emitter dot
                val ox = cx - r * 0.56f
                canvas.drawCircle(ox, cy, r * 0.24f, fillPaint)
                val innerR = r * 0.66f
                rectF.set(ox - innerR, cy - innerR, ox + innerR, cy + innerR)
                canvas.drawArc(rectF, -52f, 104f, false, strokePaint)
                val outerR = r * 1.18f
                rectF.set(ox - outerR, cy - outerR, ox + outerR, cy + outerR)
                canvas.drawArc(rectF, -48f, 96f, false, strokePaint)
            }

            Symbol.CHAIN_STEPS -> {
                // 3-step ascending domino nodes connected by crisp vector strokes
                val x1 = cx - r * 0.70f
                val y1 = cy + r * 0.52f
                val x2 = cx
                val y2 = cy
                val x3 = cx + r * 0.70f
                val y3 = cy - r * 0.52f
                canvas.drawLine(x1, y1, x2, y2, strokePaint)
                canvas.drawLine(x2, y2, x3, y3, strokePaint)
                canvas.drawCircle(x1, y1, r * 0.24f, fillPaint)
                canvas.drawCircle(x2, y2, r * 0.24f, fillPaint)
                canvas.drawCircle(x3, y3, r * 0.24f, fillPaint)
            }

            Symbol.GHOST_ORB -> {
                // Stealth segmented ring + tiny center dot
                val ringR = r * 0.82f
                rectF.set(cx - ringR, cy - ringR, cx + ringR, cy + ringR)
                canvas.drawArc(rectF, -25f, 65f, false, strokePaint)
                canvas.drawArc(rectF, 65f, 65f, false, strokePaint)
                canvas.drawArc(rectF, 155f, 65f, false, strokePaint)
                canvas.drawArc(rectF, 245f, 65f, false, strokePaint)
                canvas.drawCircle(cx, cy, r * 0.22f, fillPaint)
            }

            Symbol.CHEVRON_DOWN -> {
                path.moveTo(cx - r * 0.72f, cy - r * 0.28f)
                path.lineTo(cx, cy + r * 0.44f)
                path.lineTo(cx + r * 0.72f, cy - r * 0.28f)
                canvas.drawPath(path, strokePaint)
            }

            Symbol.CHEVRON_UP -> {
                path.moveTo(cx - r * 0.72f, cy + r * 0.28f)
                path.lineTo(cx, cy - r * 0.44f)
                path.lineTo(cx + r * 0.72f, cy + r * 0.28f)
                canvas.drawPath(path, strokePaint)
            }
        }
    }
}
