package com.example.vision

import android.graphics.Bitmap
import android.graphics.Rect
import com.example.solver.ArrowSolver
import com.example.solver.BoardState
import com.example.solver.SolveResult
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Zero-flicker, sub-millisecond tap detector for Auto-Scan mode.
 *
 * Because HighlightOverlayView paints highlighted arrows with translucent alpha (~0.72),
 * 28% of the underlying game canvas remains visible through every highlighted pixel:
 * - While the arrow is STILL ON BOARD: pixel ≈ blend(overlayColor, darkArrowColor, 0.72)
 * - The instant the user TAPS & removes it: pixel ≈ blend(overlayColor, whiteBgColor, 0.72)
 *
 * That ~60-point RGB brightness shift is universal for EVERY color on the 360-degree wheel,
 * allowing instant (~250ms) arrow disappearance detection WITHOUT EVER HIDING the floating menu
 * or the highlight overlay (0.0ms flicker!).
 */
class ZeroFlickerTapTracker(
    private val solver: ArrowSolver = ArrowSolver()
) {
    companion object {
        const val PRIMARY_OVERLAY_ALPHA = 0.72f
        const val SECONDARY_OVERLAY_ALPHA = 0.45f
    }

    sealed class TrackResult {
        data object NoChange : TrackResult()
        data class ArrowsRemoved(
            val updatedBoard: DetectedBoard,
            val updatedSolution: SolveResult,
            val removedIds: List<Int>
        ) : TrackResult()

        data object NeedsCleanRescan : TrackResult()
    }

    fun inspectLiveFrame(
        frame: Bitmap,
        currentBoard: DetectedBoard,
        currentSolution: SolveResult,
        highlightedPrimaryIds: Set<Int>,
        highlightedSecondaryIds: Set<Int>,
        primaryColorArgb: Int,
        secondaryColorArgb: Int,
        bubbleExcludeRectBitmap: Rect? = null
    ): TrackResult {
        val bmpW = frame.width
        val bmpH = frame.height
        val maskW = currentBoard.maskWidth
        val maskH = currentBoard.maskHeight
        if (maskW <= 0 || maskH <= 0 || currentBoard.board.arrows.isEmpty()) {
            return TrackResult.NeedsCleanRescan
        }

        val crop = currentBoard.maskCropRectBitmap
        val scaleX = crop.width / maskW.toFloat()
        val scaleY = crop.height / maskH.toFloat()
        val bgColor = currentBoard.bgColorArgb

        val freeNow = when (currentSolution) {
            is SolveResult.Solved -> currentSolution.freeNow
            is SolveResult.NoSolution -> currentSolution.freeNow
            SolveResult.EmptyBoard -> emptySet()
        }

        val goneFreeIds = ArrayList<Int>()
        var checkedUnhighlightedBlocked = 0
        var goneUnhighlightedBlocked = 0

        for (arrow in currentBoard.board.arrows) {
            val visual = currentBoard.visuals[arrow.id] ?: continue
            val samples = visual.sampledCoreMaskIndices
            if (samples.isEmpty()) continue

            val isPrimary = arrow.id in highlightedPrimaryIds
            val isSecondary = !isPrimary && arrow.id in highlightedSecondaryIds
            val isFree = arrow.id in freeNow

            val overlayAlpha = when {
                isPrimary -> PRIMARY_OVERLAY_ALPHA
                isSecondary -> SECONDARY_OVERLAY_ALPHA
                else -> 0f
            }
            val overlayColor = when {
                isPrimary -> primaryColorArgb
                isSecondary -> secondaryColorArgb
                else -> 0
            }

            val expectedPresent = if (overlayAlpha > 0f) {
                blendOver(overlayColor, visual.colorArgb, overlayAlpha)
            } else {
                visual.colorArgb
            }
            val expectedGone = if (overlayAlpha > 0f) {
                blendOver(overlayColor, bgColor, overlayAlpha)
            } else {
                bgColor
            }

            var validChecks = 0
            var goneVotes = 0

            for (maskIdx in samples) {
                val mx = maskIdx % maskW
                val my = maskIdx / maskW
                val bx = (crop.left + mx * scaleX).roundToInt().coerceIn(0, bmpW - 1)
                val by = (crop.top + my * scaleY).roundToInt().coerceIn(0, bmpH - 1)

                if (bubbleExcludeRectBitmap != null && bubbleExcludeRectBitmap.contains(bx, by)) {
                    continue
                }

                val px = frame.getPixel(bx, by)
                validChecks++

                val distToGone = manhattanRgb(px, expectedGone)
                val distToPresent = manhattanRgb(px, expectedPresent)

                // A pixel votes "arrow gone" when it sits noticeably closer to empty background-under-overlay
                // than to the arrow-present-under-overlay color.
                if (distToGone < distToPresent * 0.88f && distToGone < 145) {
                    goneVotes++
                }
            }

            if (validChecks < 3) continue
            val goneRatio = goneVotes.toFloat() / validChecks.toFloat()
            val arrowDisappeared = goneRatio >= 0.52f

            if (isFree) {
                if (arrowDisappeared) {
                    goneFreeIds.add(arrow.id)
                }
            } else if (!isPrimary && !isSecondary) {
                checkedUnhighlightedBlocked++
                if (arrowDisappeared) {
                    goneUnhighlightedBlocked++
                }
            }
        }

        // If a large fraction of blocked (un-tappable) arrows vanished simultaneously, the user
        // likely loaded a new level, zoomed, panned, or left the game -> perform a single clean rescan.
        if (checkedUnhighlightedBlocked >= 4 &&
            goneUnhighlightedBlocked.toFloat() / checkedUnhighlightedBlocked.toFloat() >= 0.35f
        ) {
            return TrackResult.NeedsCleanRescan
        }

        if (goneFreeIds.isEmpty()) {
            return TrackResult.NoChange
        }

        val removedSet = goneFreeIds.toHashSet()
        val survivingArrows = currentBoard.board.arrows.filter { it.id !in removedSet }

        // If the entire board was just cleared, trigger a clean rescan for the next level.
        if (survivingArrows.isEmpty()) {
            return TrackResult.NeedsCleanRescan
        }

        val updatedVisuals = LinkedHashMap<Int, DetectedArrowVisual>(survivingArrows.size * 2)
        val updatedBlockers = LinkedHashMap<Int, Set<Int>>(survivingArrows.size * 2)

        for (arrow in survivingArrows) {
            currentBoard.visuals[arrow.id]?.let { updatedVisuals[arrow.id] = it }
            val filteredBlockers = currentBoard.blockersById[arrow.id]
                .orEmpty()
                .filterTo(LinkedHashSet()) { it !in removedSet }
            updatedBlockers[arrow.id] = filteredBlockers
        }

        // Zero out removed arrows in a fresh mask copy so HighlightOverlayView drops them immediately!
        val updatedMask = IntArray(currentBoard.compIdMask.size) { i ->
            val id = currentBoard.compIdMask[i]
            if (id in removedSet) 0 else id
        }

        val updatedBoard = currentBoard.copy(
            board = BoardState(
                rows = currentBoard.board.rows,
                cols = currentBoard.board.cols,
                arrows = survivingArrows
            ),
            visuals = updatedVisuals,
            blockersById = updatedBlockers,
            compIdMask = updatedMask
        )

        // Instantly re-solve from updated in-memory blocker graph (~2-8ms, zero vision overhead!)
        val updatedSolution = if (updatedBlockers.isNotEmpty()) {
            solver.solveFromBlockerGraph(
                arrowIds = survivingArrows.map { it.id },
                blockersById = updatedBlockers,
                weightById = updatedVisuals.mapValues { it.value.pixelCount }
            )
        } else {
            solver.solve(updatedBoard.board)
        }

        return TrackResult.ArrowsRemoved(
            updatedBoard = updatedBoard,
            updatedSolution = updatedSolution,
            removedIds = goneFreeIds
        )
    }

    internal fun blendOver(fgArgb: Int, bgArgb: Int, alpha: Float): Int {
        val inv = 1f - alpha
        val r = (((fgArgb shr 16) and 0xFF) * alpha + ((bgArgb shr 16) and 0xFF) * inv).roundToInt().coerceIn(0, 255)
        val g = (((fgArgb shr 8) and 0xFF) * alpha + ((bgArgb shr 8) and 0xFF) * inv).roundToInt().coerceIn(0, 255)
        val b = ((fgArgb and 0xFF) * alpha + (bgArgb and 0xFF) * inv).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun manhattanRgb(c1: Int, c2: Int): Int {
        val dr = abs(((c1 shr 16) and 0xFF) - ((c2 shr 16) and 0xFF))
        val dg = abs(((c1 shr 8) and 0xFF) - ((c2 shr 8) and 0xFF))
        val db = abs((c1 and 0xFF) - (c2 and 0xFF))
        return dr + dg + db
    }
}
