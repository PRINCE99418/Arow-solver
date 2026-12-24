package com.example.vision

import com.example.solver.Arrow
import com.example.solver.BoardState

data class Point2D(
    val x: Float,
    val y: Float
)

data class Rect2D(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f
}

data class DetectedArrowVisual(
    val arrow: Arrow,
    val boundsInBitmap: Rect2D,
    val headCenterInBitmap: Point2D,
    val tipPointInBitmap: Point2D,
    val polylineInBitmap: List<Point2D>,
    val colorArgb: Int,
    val confidence: Float,
    val pixelCount: Int = 0,
    /** Fast sampled interior core pixels (encoded as wy * maskWidth + wx) for sub-millisecond zero-flicker tap tracking. */
    val sampledCoreMaskIndices: IntArray = IntArray(0),
    /** Full compact list of mask pixel indices (wy * maskWidth + wx) belonging to this arrow for <2ms sparse overlay rendering. */
    val maskPixelIndices: IntArray = IntArray(0)
)

/**
 * Full-fidelity detected board snapshot including:
 * - Discrete [BoardState] for compatibility & grid debugging
 * - Pixel-exact blocker graph [blockersById] from lane-centered ray casting
 * - Exact pixel-ID segmentation mask ([maskWidth], [maskHeight], [compIdMask], [maskCropRectBitmap])
 *   used by HighlightOverlayView to trace and recolor each safe arrow's exact shape with zero circles/boxes!
 * - Detected [bgColorArgb] so ZeroFlickerTapTracker detects tapped arrows without ever hiding the overlay!
 */
data class DetectedBoard(
    val board: BoardState,
    val boardRectBitmap: Rect2D,
    val cellWidthPx: Float,
    val cellHeightPx: Float,
    val visuals: Map<Int, DetectedArrowVisual>,
    val bitmapWidth: Int,
    val bitmapHeight: Int,
    val autoDetected: Boolean,
    val blockersById: Map<Int, Set<Int>> = emptyMap(),
    val maskWidth: Int = 0,
    val maskHeight: Int = 0,
    val maskCropRectBitmap: Rect2D = boardRectBitmap,
    val compIdMask: IntArray = IntArray(0),
    val estimatedStrokeWidthPx: Float = 5f,
    val bgColorArgb: Int = 0xFFFFFFFF.toInt(),
    val occludedByBubbleIds: Set<Int> = emptySet(),
    val rawObstacleBlockedIds: Set<Int> = emptySet()
)

sealed class DetectionOutcome {
    data class Found(val detectedBoard: DetectedBoard) : DetectionOutcome()
    data class BoardNotFound(val reason: String) : DetectionOutcome()
}
