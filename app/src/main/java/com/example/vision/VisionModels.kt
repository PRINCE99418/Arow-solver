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
    val polylineInBitmap: List<Point2D>,
    val colorArgb: Int,
    val confidence: Float
)

data class DetectedBoard(
    val board: BoardState,
    val boardRectBitmap: Rect2D,
    val cellWidthPx: Float,
    val cellHeightPx: Float,
    val visuals: Map<Int, DetectedArrowVisual>,
    val bitmapWidth: Int,
    val bitmapHeight: Int,
    val autoDetected: Boolean
)

sealed class DetectionOutcome {
    data class Found(val detectedBoard: DetectedBoard) : DetectionOutcome()
    data class BoardNotFound(val reason: String) : DetectionOutcome()
}
