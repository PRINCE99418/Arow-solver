package com.example.vision

import com.example.solver.ArrowSolver
import com.example.solver.SolveResult
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Real-world accuracy benchmark against the user's Level 44 screenshot
 * (104 real arrows + floating pause bubble visible on top-left + 3 red blocked arrows).
 *
 * Verifies:
 * 1. The floating circular orb is AUTOMATICALLY rejected (exact 104/104 real arrows detected!).
 * 2. The full 104-arrow board solves 100% cleanly (`SolveResult.Solved`).
 * 3. ZERO red blocked arrows are ever misclassified as `freeNow`.
 */
class RealLevel44VisionTest {

    @Test
    fun detectAndSolve_realLevel44Screenshot_exact104ArrowsAndZeroBlockedInFreeNow() {
        val candidates = listOf(
            File("public/assets/aistudio/Screenshot_2026-12-11-18-11-47-987_com.easybrain.arrow.puzzle.game_a37ea3cf.jpg"),
            File("../public/assets/aistudio/Screenshot_2026-12-11-18-11-47-987_com.easybrain.arrow.puzzle.game_a37ea3cf.jpg")
        )
        val imgFile = candidates.firstOrNull { it.exists() } ?: return

        val buffered = ImageIO.read(imgFile)
        val w = buffered.width
        val h = buffered.height
        val pixels = IntArray(w * h)
        buffered.getRGB(0, 0, w, h, pixels, 0, w)

        val startMs = System.currentTimeMillis()
        // Notice: calibration=null AND excludeRectBitmap=null — anti-blob filter alone rejects the orb!
        val outcome = PixelBufferAnalyzer().analyze(pixels, w, h, calibration = null)
        val detectMs = System.currentTimeMillis() - startMs

        println("LEVEL 44 (${w}x${h}) outcome=$outcome detectMs=$detectMs")
        assertTrue("Expected board found, got $outcome", outcome is DetectionOutcome.Found)
        val detected = (outcome as DetectionOutcome.Found).detectedBoard

        val solver = ArrowSolver()
        val solveResult = solver.solveFromBlockerGraph(
            arrowIds = detected.board.arrows.map { it.id },
            blockersById = detected.blockersById,
            weightById = detected.visuals.mapValues { it.value.pixelCount }
        )

        val freeNow = when (solveResult) {
            is SolveResult.Solved -> solveResult.freeNow
            is SolveResult.NoSolution -> solveResult.freeNow
            SolveResult.EmptyBoard -> emptySet()
        }

        println("LEVEL 44 DETECTED=${detected.board.arrows.size} (target=104), stroke=${detected.estimatedStrokeWidthPx}px, freeNow=${freeNow.size}, result=${solveResult::class.simpleName}")

        // 1. Floating orb must be 100% eliminated -> exact 104 real arrows!
        assertEquals(
            "Expected exact 104 real arrows (floating orb must be auto-rejected)",
            104,
            detected.board.arrows.size
        )

        // 2. Full 104-arrow puzzle must solve completely!
        assertTrue(
            "Expected full Level 44 solution, got $solveResult",
            solveResult is SolveResult.Solved
        )
        assertTrue("Expected >= 6 truly safe arrows on Level 44", freeNow.size >= 6)

        // 3. ZERO red blocked arrows may EVER appear in freeNow!
        var redArrowCount = 0
        for (a in detected.board.arrows) {
            val v = detected.visuals[a.id] ?: continue
            val r = (v.colorArgb shr 16) and 0xFF
            val g = (v.colorArgb shr 8) and 0xFF
            val b = v.colorArgb and 0xFF
            val isRed = r > g + 60 && r > b + 60
            val isFree = a.id in freeNow
            if (isRed) {
                redArrowCount++
                assertFalse(
                    "Red blocked arrow id=${a.id} must NEVER be marked freeNow!",
                    isFree
                )
            }
            if (isFree || isRed) {
                println(
                    "  id=${a.id} dir=${a.direction} free=$isFree red=$isRed px=${v.pixelCount} " +
                        "blockers=${detected.blockersById[a.id]}"
                )
            }
        }
        assertEquals("Expected all 3 red blocked arrows detected as blocked", 3, redArrowCount)
    }

    @Test
    fun detectLevel44_rejectsTranslucentGhostOverlayPaintedOnEmptyWhiteSpace() {
        val candidates = listOf(
            File("public/assets/aistudio/Screenshot_2026-12-11-18-11-47-987_com.easybrain.arrow.puzzle.game_a37ea3cf.jpg"),
            File("../public/assets/aistudio/Screenshot_2026-12-11-18-11-47-987_com.easybrain.arrow.puzzle.game_a37ea3cf.jpg")
        )
        val imgFile = candidates.firstOrNull { it.exists() } ?: return

        val buffered = ImageIO.read(imgFile)
        val w = buffered.width
        val h = buffered.height
        val pixels = IntArray(w * h)
        buffered.getRGB(0, 0, w, h, pixels, 0, w)

        // Paint a synthetic translucent green highlight ghost (alpha 0.72 over white) in EMPTY space
        // on the top-right empty area (x=760..860, y=560..566 + arrowhead) where NO real arrow exists!
        val overlayGreen = 0xFF00E676.toInt()
        val ghostOverWhite = ZeroFlickerTapTracker().blendOver(overlayGreen, 0xFFFFFFFF.toInt(), 0.72f)
        for (y in 560..566) {
            for (x in 760..860) {
                pixels[y * w + x] = ghostOverWhite
            }
        }
        for (dy in -10..10) {
            val half = 10 - kotlin.math.abs(dy)
            for (dx in 0..half) {
                pixels[(563 + dy) * w + (852 + dx)] = ghostOverWhite
            }
        }

        val outcome = PixelBufferAnalyzer().analyze(
            fullPixels = pixels,
            bmpW = w,
            bmpH = h,
            calibration = null,
            ignoreOverlayColorArgb = overlayGreen
        )
        assertTrue("Expected board found, got $outcome", outcome is DetectionOutcome.Found)
        val detected = (outcome as DetectionOutcome.Found).detectedBoard

        // Ghost overlay on empty white space MUST be 100% rejected -> STILL exact 104 real arrows!
        assertEquals(
            "Ghost overlay on empty white space must be rejected (expected 104, not 105)",
            104,
            detected.board.arrows.size
        )
    }
}
