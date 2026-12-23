package com.example.autotap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TurboEtaEstimatorTest {

    @Test
    fun computeRemainingWaves_linearChainReturnsExactDepth() {
        val ids = listOf(1, 2, 3, 4)
        val blockers = mapOf(
            1 to emptySet<Int>(),
            2 to setOf(1),
            3 to setOf(2),
            4 to setOf(3)
        )
        assertEquals(4, TurboEtaEstimator.computeRemainingWaves(ids, blockers))
    }

    @Test
    fun computeRemainingWaves_parallelWaveReturnsOne() {
        val ids = listOf(10, 11, 12, 13, 14)
        val blockers = ids.associateWith { emptySet<Int>() }
        assertEquals(1, TurboEtaEstimator.computeRemainingWaves(ids, blockers))
    }

    @Test
    fun estimateRemainingMs_ultraTurbo104ArrowsUnder20Seconds() {
        val etaMs = TurboEtaEstimator.estimateRemainingMs(
            remainingArrows = 104,
            remainingWaves = 14,
            isUltraTurbo = true
        )
        assertTrue("Expected Ultra Turbo ETA for 104 arrows to be 1.5s..15s, got ${etaMs}ms", etaMs in 1_500L..15_000L)
        val compact = TurboEtaEstimator.formatEtaCompact(etaMs)
        assertTrue("Compact ETA should end with 's', got $compact", compact.endsWith("s"))
    }

    @Test
    fun estimateRemainingMs_adaptsToLiveMeasuredPace() {
        val initialEta = TurboEtaEstimator.estimateRemainingMs(
            remainingArrows = 50,
            remainingWaves = 6,
            isUltraTurbo = true,
            clearedSoFar = 0,
            elapsedMs = 0L
        )
        val slowerLiveEta = TurboEtaEstimator.estimateRemainingMs(
            remainingArrows = 50,
            remainingWaves = 6,
            isUltraTurbo = true,
            clearedSoFar = 20,
            elapsedMs = 4_000L // 200ms/arrow observed
        )
        assertTrue("Live slower pace should smoothly adjust ETA upward", slowerLiveEta > initialEta)
    }
}
