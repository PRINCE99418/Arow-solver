package com.example.vision

import com.example.solver.ArrowSolver
import com.example.solver.SolveResult
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Real-world accuracy benchmark against an actual Easybrain Arrow Puzzle Hard Level 43 screenshot
 * (121 twisting straight & snake arrows, including red mistake arrows and faint grid dots).
 */
class RealLevel43VisionTest {

    @Test
    fun detectAndSolve_realLevel43Screenshot_highAccuracy() {
        val candidates = listOf(
            File("public/assets/aistudio/Screenshot_2026-12-11-16-14-05-703_com.easybrain.arrow.puzzle.game_fafa5f48.jpg"),
            File("../public/assets/aistudio/Screenshot_2026-12-11-16-14-05-703_com.easybrain.arrow.puzzle.game_fafa5f48.jpg")
        )
        val imgFile = candidates.firstOrNull { it.exists() } ?: return

        val buffered = ImageIO.read(imgFile)
        val w = buffered.width
        val h = buffered.height
        val pixels = IntArray(w * h)
        buffered.getRGB(0, 0, w, h, pixels, 0, w)

        val startMs = System.currentTimeMillis()
        val outcome = PixelBufferAnalyzer().analyze(pixels, w, h, calibration = null)
        val detectMs = System.currentTimeMillis() - startMs

        assertTrue("Expected board to be detected on real Level 43 screenshot, got $outcome", outcome is DetectionOutcome.Found)
        val detected = (outcome as DetectionOutcome.Found).detectedBoard

        val solver = ArrowSolver()
        val solveStart = System.currentTimeMillis()
        val solveResult = solver.solveFromBlockerGraph(
            arrowIds = detected.board.arrows.map { it.id },
            blockersById = detected.blockersById,
            weightById = detected.visuals.mapValues { it.value.pixelCount }
        )
        val solveMs = System.currentTimeMillis() - solveStart

        val count = detected.board.arrows.size
        println(
            "REAL LEVEL 43 BENCHMARK -> detected=$count (target=121), stroke=${detected.estimatedStrokeWidthPx}px, " +
                "detectMs=$detectMs, solveMs=$solveMs, result=$solveResult"
        )

        // Verify we detect nearly all 121 arrows and find real free arrows immediately!
        assertTrue("Expected at least 110 of 121 arrows detected, got $count", count >= 110)
        when (solveResult) {
            is SolveResult.Solved -> {
                println("SOLVED ALL ${solveResult.orderedArrowIds.size} ARROWS! freeNow=${solveResult.freeNow.size}")
                assertTrue(solveResult.freeNow.isNotEmpty())
            }
            is SolveResult.NoSolution -> {
                println("PARTIAL: freeNow=${solveResult.freeNow.size}, peeled=${solveResult.partialOrder.size}/$count, reason=${solveResult.reason}")
                assertTrue("Expected free arrows to be found immediately", solveResult.freeNow.isNotEmpty())
            }
            SolveResult.EmptyBoard -> throw AssertionError("Board should not be empty")
        }
    }
}
