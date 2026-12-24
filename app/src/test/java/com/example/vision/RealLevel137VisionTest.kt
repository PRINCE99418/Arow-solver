package com.example.vision

import com.example.solver.ArrowSolver
import com.example.solver.SolveResult
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Regression test against the user's real Level 137 screenshot
 * (152 arrows in a non-square BUNNY silhouette, thin dark navy strokes,
 * sharp U-turns/zigzags, translucent liquid glass orb at top-left).
 */
class RealLevel137VisionTest {

    @Test
    fun detectAndSolve_realLevel137BunnyScreenshot_exact152ArrowsAndHighConfidence() {
        val candidates = listOf(
            File("public/assets/aistudio/Screenshot_2026-12-24-12-16-30-445_com.easybrain.arrow.puzzle.game_60dd0e2a.jpg"),
            File("../public/assets/aistudio/Screenshot_2026-12-24-12-16-30-445_com.easybrain.arrow.puzzle.game_60dd0e2a.jpg")
        )
        val imgFile = candidates.firstOrNull { it.exists() }
        assumeTrue("Level 137 benchmark screenshot missing", imgFile != null)

        val buffered = ImageIO.read(imgFile!!)
        val w = buffered.width
        val h = buffered.height
        val pixels = IntArray(w * h)
        buffered.getRGB(0, 0, w, h, pixels, 0, w)

        val analyzer = PixelBufferAnalyzer()
        val outcome = analyzer.analyze(pixels, w, h, calibration = null)
        assertTrue("Expected Found on Level 137, got $outcome", outcome is DetectionOutcome.Found)

        val detected = (outcome as DetectionOutcome.Found).detectedBoard
        assertEquals(
            "Level 137 bunny must detect exact 152 arrows (no orb leak or merge)",
            152,
            detected.board.arrows.size
        )

        val lowConfCount = detected.visuals.values.count { it.confidence < 0.68f }
        assertEquals("Expected zero low-confidence arrows on Level 137", 0, lowConfCount)

        val solver = ArrowSolver()
        val solve = solver.solveFromBlockerGraph(
            arrowIds = detected.board.arrows.map { it.id },
            blockersById = detected.blockersById,
            weightById = detected.visuals.mapValues { it.value.pixelCount }
        )
        assertTrue("Level 137 bunny must solve completely without cycles, got $solve", solve is SolveResult.Solved)

        val freeNow = (solve as SolveResult.Solved).freeNow
        val safeFreeNow = freeNow - detected.rawObstacleBlockedIds - detected.occludedByBubbleIds
        assertTrue(
            "Expected at least 25 unobstructed safe free arrows (got ${safeFreeNow.size}, rawBlocked=${detected.rawObstacleBlockedIds})",
            safeFreeNow.size >= 25
        )
        assertTrue(
            "Unfiltered arrow rays crossing the top-left orb must fail-closed into rawObstacleBlockedIds",
            detected.rawObstacleBlockedIds.contains(8)
        )
        // Confirm U-turn/zigzag polylines preserve bends (not collapsed to 2-point chords)
        val topLeftZigzag = detected.visuals.values.firstOrNull {
            it.boundsInBitmap.top < 590f && it.boundsInBitmap.left < 150f
        }
        assertTrue(
            "Top-left zigzag bunny ear arrow must keep multiple polyline vertices for exact U-turn alignment",
            topLeftZigzag != null && topLeftZigzag.polylineInBitmap.size >= 4
        )
    }
}
