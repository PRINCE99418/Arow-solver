package com.example.autotap

import com.example.solver.SolveResult
import com.example.vision.DetectedBoard
import kotlin.math.max
import kotlin.math.roundToLong

enum class BoardDifficultyRating(val labelEn: String, val labelHi: String) {
    EASY("EASY", "EASY"),
    MEDIUM("MEDIUM", "MEDIUM"),
    HARD("HARD", "HARD"),
    INSANE("INSANE", "INSANE")
}

data class BoardDifficultyReport(
    val totalArrows: Int,
    val safeNowCount: Int,
    val waveDepth: Int,
    val maxUnblockImpact: Int,
    val bestUnblockerId: Int?,
    val rating: BoardDifficultyRating
)

/**
 * Pure-Kotlin real-time ETA estimator and board complexity analyzer.
 * Computes exact topological wave depth from the solver's blocker graph in <0.2ms,
 * blends analytical tap/wave timing with actual live clear throughput, and ranks
 * the #1 Key Sniper unblocker arrow on any live board (Level 1 to 1000+).
 */
object TurboEtaEstimator {

    /**
     * Computes how many sequential dependency waves remain in [blockersById].
     * Arrows with 0 blockers clear together in Wave 1, unlocking Wave 2, etc.
     */
    fun computeRemainingWaves(
        arrowIds: Collection<Int>,
        blockersById: Map<Int, Set<Int>>
    ): Int {
        if (arrowIds.isEmpty()) return 0
        val activeSet = arrowIds.toHashSet()
        val remainingBlockers = HashMap<Int, HashSet<Int>>(activeSet.size * 2)
        val dependents = HashMap<Int, ArrayList<Int>>(activeSet.size * 2)

        for (id in activeSet) {
            val filtered = HashSet<Int>()
            for (b in blockersById[id].orEmpty()) {
                if (b != id && b in activeSet) {
                    filtered.add(b)
                    dependents.getOrPut(b) { ArrayList() }.add(id)
                }
            }
            remainingBlockers[id] = filtered
        }

        var currentWave = activeSet.filter { remainingBlockers[it].isNullOrEmpty() }
        var waves = 0
        var cleared = 0

        while (currentWave.isNotEmpty()) {
            waves++
            cleared += currentWave.size
            val nextWave = ArrayList<Int>()
            for (freedId in currentWave) {
                for (dep in dependents[freedId].orEmpty()) {
                    val blk = remainingBlockers[dep] ?: continue
                    if (blk.remove(freedId) && blk.isEmpty()) {
                        nextWave.add(dep)
                    }
                }
            }
            currentWave = nextWave
        }

        // Fallback if a partial graph has remaining unresolved nodes
        if (cleared < activeSet.size) {
            waves += max(1, (activeSet.size - cleared + 5) / 6)
        }
        return waves.coerceAtLeast(1)
    }

    /**
     * Finds the single highest-impact safe arrow right now (Tool #1: Key Sniper) and
     * computes board difficulty & wave depth (Tool #4: Board Analyzer).
     */
    fun analyzeBoard(
        detectedBoard: DetectedBoard,
        solveResult: SolveResult
    ): BoardDifficultyReport {
        val arrows = detectedBoard.board.arrows
        val arrowIds = arrows.map { it.id }
        val freeNow = when (solveResult) {
            is SolveResult.Solved -> solveResult.freeNow
            is SolveResult.NoSolution -> solveResult.freeNow
            SolveResult.EmptyBoard -> emptySet()
        }
        val ordered = when (solveResult) {
            is SolveResult.Solved -> solveResult.orderedArrowIds
            is SolveResult.NoSolution -> solveResult.partialOrder
            SolveResult.EmptyBoard -> emptyList()
        }

        val waveDepth = computeRemainingWaves(arrowIds, detectedBoard.blockersById)

        var bestId = ordered.firstOrNull { it in freeNow } ?: freeNow.firstOrNull()
        var bestImmediate = -1
        var bestTotalDeps = -1
        for (candId in freeNow) {
            var immediate = 0
            var totalDeps = 0
            for ((otherId, blockers) in detectedBoard.blockersById) {
                if (otherId == candId) continue
                if (candId in blockers) {
                    totalDeps++
                    if (blockers.size == 1) immediate++
                }
            }
            if (immediate > bestImmediate || (immediate == bestImmediate && totalDeps > bestTotalDeps)) {
                bestImmediate = immediate
                bestTotalDeps = totalDeps
                bestId = candId
            }
        }

        val score = arrows.size + waveDepth * 4
        val rating = when {
            score >= 135 -> BoardDifficultyRating.INSANE
            score >= 85 -> BoardDifficultyRating.HARD
            score >= 42 -> BoardDifficultyRating.MEDIUM
            else -> BoardDifficultyRating.EASY
        }

        return BoardDifficultyReport(
            totalArrows = arrows.size,
            safeNowCount = freeNow.size,
            waveDepth = waveDepth,
            maxUnblockImpact = bestImmediate.coerceAtLeast(0),
            bestUnblockerId = bestId,
            rating = rating
        )
    }

    /**
     * Estimates remaining clear time in milliseconds for Ultra Turbo 20ms or standard Auto-Play.
     * Dynamically blends the analytical wave+tap model with live observed throughput once >= 6
     * arrows have been cleared in the current run.
     */
    fun estimateRemainingMs(
        remainingArrows: Int,
        remainingWaves: Int,
        isUltraTurbo: Boolean,
        autoTapDelayMs: Long = 280L,
        clearedSoFar: Int = 0,
        elapsedMs: Long = 0L
    ): Long {
        if (remainingArrows <= 0) return 0L
        val safeWaves = remainingWaves.coerceAtLeast(1)

        val analyticalMs = if (isUltraTurbo) {
            val tapTimeMs = remainingArrows * 38L // 12ms stroke + 20ms cadence + ~6ms IPC
            val waveConfirmMs = safeWaves * 85L   // 20ms live polling + <4ms render
            val periodicResyncMs = (safeWaves / 8) * 320L
            tapTimeMs + waveConfirmMs + periodicResyncMs
        } else {
            val perTapMs = autoTapDelayMs.coerceIn(220L, 800L) + 45L
            val tapTimeMs = remainingArrows * perTapMs
            val waveScanMs = safeWaves * 520L
            tapTimeMs + waveScanMs
        }

        if (clearedSoFar >= 6 && elapsedMs >= 600L) {
            val observedMsPerArrow = (elapsedMs.toDouble() / clearedSoFar.toDouble())
                .coerceIn(if (isUltraTurbo) 28.0 else 180.0, if (isUltraTurbo) 350.0 else 1600.0)
            val liveProjectionMs = (remainingArrows * observedMsPerArrow).roundToLong()
            val liveWeight = (clearedSoFar / 18.0).coerceIn(0.25, 0.72)
            return (analyticalMs * (1.0 - liveWeight) + liveProjectionMs * liveWeight)
                .roundToLong()
                .coerceAtLeast(200L)
        }

        return analyticalMs.coerceAtLeast(200L)
    }

    fun formatEtaCompact(etaMs: Long): String {
        if (etaMs <= 0L) return "0.0s"
        val secs = etaMs / 1000.0
        return when {
            secs >= 60.0 -> {
                val mins = (etaMs / 60_000L).toInt()
                val remSec = ((etaMs % 60_000L) / 1000L).toInt()
                "~${mins}m ${remSec}s"
            }
            secs >= 10.0 -> "~${secs.roundToLong()}s"
            else -> String.format("~%.1fs", secs)
        }
    }

    fun formatDurationPrecise(durationMs: Long): String {
        if (durationMs <= 0L) return "--"
        val secs = durationMs / 1000.0
        return if (secs >= 60.0) {
            val mins = (durationMs / 60_000L).toInt()
            val remSec = ((durationMs % 60_000L) / 1000L).toInt()
            "${mins}m ${remSec}s"
        } else {
            String.format("%.1fs", secs)
        }
    }
}
